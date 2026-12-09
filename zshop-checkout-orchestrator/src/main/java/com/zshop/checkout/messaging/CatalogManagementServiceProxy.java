package com.zshop.checkout.messaging;

import com.zshop.checkout.config.CheckoutMessagingProperties;
import com.zshop.contract.catalogmanagement.command.ReleaseStockCommand;
import com.zshop.contract.catalogmanagement.command.ReserveStockCommand;
import io.eventuate.tram.commands.consumer.CommandWithDestination;
import io.eventuate.tram.commands.consumer.CommandWithDestinationBuilder;
import org.springframework.stereotype.Component;

@Component
public class CatalogManagementServiceProxy {

    private final CheckoutMessagingProperties messagingProperties;

    public CatalogManagementServiceProxy(CheckoutMessagingProperties messagingProperties) {
        this.messagingProperties = messagingProperties;
    }

    public CommandWithDestination reserveStock(ReserveStockCommand reserveStockCommand) {
        return CommandWithDestinationBuilder
                .send(reserveStockCommand)
                .to(messagingProperties.getCatalogDestination())
                .build();
    }

    public CommandWithDestination releaseStock(ReleaseStockCommand releaseStockCommand) {
        return CommandWithDestinationBuilder
                .send(releaseStockCommand)
                .to(messagingProperties.getCatalogDestination())
                .build();
    }
}
