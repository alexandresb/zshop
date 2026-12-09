package com.zshop.paymentprocessing.application;

import com.zshop.contract.paymentprocessing.reply.PaymentAuthorizedReply;
import com.zshop.contract.paymentprocessing.reply.PaymentDeclinedReply;
import com.zshop.paymentprocessing.domain.Payment;
import com.zshop.paymentprocessing.messaging.reply.PaymentReplyContext;
import com.zshop.paymentprocessing.messaging.reply.PaymentReplyContextRepository;
import io.eventuate.tram.commands.consumer.CommandHandlerReplyBuilder;
import io.eventuate.tram.commands.consumer.CommandReplyProducer;
import io.eventuate.tram.messaging.common.Message;
import io.eventuate.tram.messaging.producer.MessageProducer;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Component
public class PaymentProcessingFacade {
    private final PaymentApplicationService paymentApplicationService;

    private final PaymentReplyContextRepository paymentReplyContextRepository;
    private final CommandReplyProducer commandReplyProducer;

    //le bean MessageProducer est fourni par Spring en argument de méthode - il est injecté dans l'arg messageProducer
    public PaymentProcessingFacade(PaymentApplicationService paymentApplicationService,
                                   PaymentReplyContextRepository paymentReplyContextRepository,
                                   MessageProducer messageProducer) {
        this.paymentApplicationService = paymentApplicationService;
        this.paymentReplyContextRepository = paymentReplyContextRepository;
        //création d'un d'un reply producer en s'appuyant sur le Message producer fourni par ETS
        this.commandReplyProducer =new CommandReplyProducer(messageProducer);
    }

    @Transactional
    public void authorizePayment(Long paymentId) {
      PaymentReplyContext paymentReplyContext = findPaymentReplyContext(paymentId);
      PaymentTransition transition = paymentApplicationService.authorizePayment(paymentId);
      /*si pas de changement du paiement on retourne.
        protège contre l'envoi d'une seconde réponde dans le cas où une requête wehhook identique est reçue
                => on garantie l'idempotence*/
        if(!transition.changed()) return;

        Payment payment = transition.payment();
        Message reply = CommandHandlerReplyBuilder.withSuccess(
                new PaymentAuthorizedReply(payment.getId(), payment.getCheckoutId())
        );
        //envoi de la réponse
        enqueueReply(paymentReplyContext, reply);

    }

    @Transactional
    public void declinePayment(Long paymentId, String reason) {
        PaymentReplyContext paymentReplyContext = findPaymentReplyContext(paymentId);
        PaymentTransition transition = paymentApplicationService.declinePayment(paymentId, reason);
        if(!transition.changed()) return;
        Payment payment = transition.payment();
        //que le paiement soit validé ou décliné, il s'agit d'une étape métier réussie d'où withSuccess
        Message reply = CommandHandlerReplyBuilder.withSuccess(
                new PaymentDeclinedReply(payment.getId(),
                        payment.getCheckoutId(),
                        payment.getFailureReason())
                );
        enqueueReply(paymentReplyContext, reply);
    }

    @Transactional(readOnly = true)
    public PendingInformation obtainPaymentInformation(UUID checkoutId) {
        Payment pendingPayment = paymentApplicationService.getPaymentByCheckoutId(checkoutId);
        if(pendingPayment == null) return null;

        return new PendingInformation(pendingPayment.getId(),
                pendingPayment.getCheckoutId(),
                pendingPayment.getStatus(),
                pendingPayment.getRedirectUrl(),
                pendingPayment.getFailureReason());

    }

    //corrélation et émission des replies
    private PaymentReplyContext findPaymentReplyContext(Long paymentId) {
        return paymentReplyContextRepository.findById(paymentId)
                .orElseThrow(() -> new IllegalStateException(
                        "No payment reply context found for payment %s".formatted(paymentId))
                );
    }
    private void enqueueReply (PaymentReplyContext replyContext, Message reply) {
        //si la réponse est déjà dans la table message
        // si le contexte ne peut pas être marqué pour indiquer la mise en queue de la reply dans la table message
        //la méthode signie que l'émission a été enregistrée transactionnellement, pas que la reply a été livrée
        if(!replyContext.markReplyEnqueued()){
            throw new IllegalStateException(
                    "Reply already enqueued for payment %s"
                            .formatted(replyContext.getPaymentId()));
        }
        commandReplyProducer.sendReplies(replyContext.totReplyToken(), reply);
    }
}
