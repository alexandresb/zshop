package com.zshop.checkout.messaging;

import com.zshop.checkout.config.CheckoutMessagingProperties;
import com.zshop.contract.paymentprocessing.command.CreatePendingPaymentCommand;
import io.eventuate.tram.commands.consumer.CommandWithDestination;
import io.eventuate.tram.commands.consumer.CommandWithDestinationBuilder;
import org.springframework.stereotype.Component;

@Component
public class PaymentProcessingServiceProxy {

    private final CheckoutMessagingProperties messagingProperties;

    public PaymentProcessingServiceProxy(CheckoutMessagingProperties messagingProperties) {
        this.messagingProperties = messagingProperties;
    }

    public CommandWithDestination initiatePaymentProcessing(CreatePendingPaymentCommand createPendingPaymentCommand){
        return CommandWithDestinationBuilder
                .send(createPendingPaymentCommand)
                .to(messagingProperties.getPaymentDestination())
                .build();
    }
}
