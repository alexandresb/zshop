package com.zshop.paymentprocessing.messaging;

import com.zshop.contract.paymentprocessing.command.CreatePendingPaymentCommand;
import com.zshop.paymentprocessing.application.PaymentApplicationService;
import com.zshop.paymentprocessing.config.MessagingProperties;
import com.zshop.paymentprocessing.domain.Payment;
import com.zshop.paymentprocessing.messaging.reply.PaymentReplyContext;
import com.zshop.paymentprocessing.messaging.reply.PaymentReplyContextRepository;
import com.zshop.contract.paymentprocessing.reply.PaymentCreationFailedReply;
import com.zshop.paymentprocessing.application.PspSessionCreationException;

import io.eventuate.tram.commands.consumer.CommandMessage;
import io.eventuate.tram.commands.consumer.CommandHandlers;
import io.eventuate.tram.commands.consumer.CommandReplyToken;
import io.eventuate.tram.sagas.participant.SagaCommandHandlersBuilder;
import io.eventuate.tram.commands.consumer.CommandHandlerReplyBuilder;
import io.eventuate.tram.commands.consumer.CommandReplyProducer;
import io.eventuate.tram.messaging.common.Message;
import io.eventuate.tram.messaging.producer.MessageProducer;

import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Objects;

@Component
public class PaymentProcessingCommandHandlers {

    private final PaymentApplicationService paymentApplicationService;
    private final PaymentReplyContextRepository paymentReplyContextRepository;

    private final MessagingProperties messagingProperties;
    private final CommandReplyProducer commandReplyProducer;

    public PaymentProcessingCommandHandlers(PaymentApplicationService paymentApplicationService,
                                            MessagingProperties messagingProperties,
                                            PaymentReplyContextRepository paymentReplyContextRepository,
                                            MessageProducer messageProducer
    ) {
        this.paymentApplicationService = paymentApplicationService;
        this.messagingProperties = messagingProperties;
        this.paymentReplyContextRepository = paymentReplyContextRepository;
        this.commandReplyProducer = new CommandReplyProducer(messageProducer);
    }

    public CommandHandlers commandHandlers() {
        return SagaCommandHandlersBuilder
                .fromChannel(messagingProperties.getListeningDestination())
                .onMessage(
                        CreatePendingPaymentCommand.class,
                        this::handleCreatePendingPayment
                )
                .build();
    }

    private void handleCreatePendingPayment(
            CommandMessage<CreatePendingPaymentCommand> commandMessage,
            CommandReplyToken replyToken
    ) {
        CreatePendingPaymentCommand command = commandMessage.getCommand();

        Payment payment;
        try{
            //création d'un pending payment - une exception est levée en cas d'échec à l'appel du PSP
            payment =paymentApplicationService.createPendingPayment(command.checkoutId(), command.amount());

        } catch (PspSessionCreationException pspSessionCreationException) {
            //on crée une réponse d'échec
            Message failureReply = CommandHandlerReplyBuilder.withFailure(
                    new PaymentCreationFailedReply(
                            command.checkoutId(),
                            pspSessionCreationException.getMessage()
                    )
            );
            //le producteur envoie à l'orchestrateur une réponse indiquant un échec
            commandReplyProducer.sendReplies(replyToken, failureReply);
            return;
        }

        //existingContext est de type Optional<PaymentReplyContext>
        var existingContext = paymentReplyContextRepository.findById(payment.getId());
        if (existingContext.isPresent()) {
            //on extrait le token de ce contexte (reconstruction à partir du contexte)
            CommandReplyToken existingToken = existingContext.get().totReplyToken();
            //si pour un même paiement, le token retrouvé depuis la base diverge
            // du token reçu lors de l'exécution de la méthode handler la commande ETS...
            if (!Objects.equals(
                    existingToken.getReplyChannel(),
                    replyToken.getReplyChannel()
            ) || !Objects.equals(
                    existingToken.getReplyHeaders(),
                    replyToken.getReplyHeaders()
            )) {
                //...alors on lève une exception car il y a une incohérence dans le workflow saga :
                //car un paiement donné ne peut être associé à plusieurs commandes saga
                throw new IllegalStateException(
                        "Payment %s is already associated with another saga command"
                                .formatted(payment.getId())
                );
            }
            //interruption de la méthode si le token a déjà été persisté - l'évènement ne sera pas republié
            return;

        }

        //si le token n'a pas été retrouvé en base, on  persiste le contexte de corrélation embarquant ce token
        PaymentReplyContext paymentReplyContext = PaymentReplyContext.create(payment.getId(), replyToken);
        paymentReplyContextRepository.save(paymentReplyContext);
        //pas de reply immédiate en fin de méthode
    }
    //en fin de transaction Eventuate payementReplyContext est inséré dans sa table payment_reply_contexts
    //en cas d'échec de contact du PSP, la réponse d'échec est enregistré dans la table eventuate.message
}