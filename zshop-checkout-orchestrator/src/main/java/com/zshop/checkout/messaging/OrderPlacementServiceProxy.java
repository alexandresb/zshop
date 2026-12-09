package com.zshop.checkout.messaging;


import com.zshop.checkout.config.CheckoutMessagingProperties;
import com.zshop.contract.orderplacement.command.ApproveOrderCommand;
import com.zshop.contract.orderplacement.command.CreateOrderCommand;
import com.zshop.contract.orderplacement.command.RejectOrderCommand;
import io.eventuate.tram.commands.consumer.CommandWithDestination;
import io.eventuate.tram.commands.consumer.CommandWithDestinationBuilder;
import org.springframework.stereotype.Component;

@Component
public class OrderPlacementServiceProxy {

    private final CheckoutMessagingProperties messagingProperties;

    public OrderPlacementServiceProxy(CheckoutMessagingProperties messagingProperties) {
        this.messagingProperties = messagingProperties;
    }

    public CommandWithDestination createOrder(CreateOrderCommand createOrderCommand) {
        return CommandWithDestinationBuilder
                .send(createOrderCommand)
                .to(messagingProperties.getOrderDestination())
                .build();
    }

    public CommandWithDestination rejectOrder(RejectOrderCommand rejectOrderCommand) {
        return CommandWithDestinationBuilder
                .send(rejectOrderCommand)
                .to(messagingProperties.getOrderDestination())
                .build();
    }

    public CommandWithDestination approveOrder(ApproveOrderCommand approveOrderCommand) {
        return CommandWithDestinationBuilder
                .send(approveOrderCommand)
                .to(messagingProperties.getOrderDestination())
                .build();
    }
}
