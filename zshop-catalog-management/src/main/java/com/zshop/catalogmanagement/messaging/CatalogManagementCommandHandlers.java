package com.zshop.catalogmanagement.messaging;

import com.zshop.catalogmanagement.application.CatalogApplicationService;
import com.zshop.catalogmanagement.application.ItemNotFoundException;
import com.zshop.catalogmanagement.config.MessagingProperties;
import com.zshop.catalogmanagement.domain.InsufficientStockException;
import com.zshop.catalogmanagement.domain.StockReservation;
import com.zshop.contract.catalogmanagement.command.ReleaseStockCommand;
import com.zshop.contract.catalogmanagement.command.ReserveStockCommand;
import com.zshop.contract.catalogmanagement.reply.StockReleasedReply;
import com.zshop.contract.catalogmanagement.reply.StockReservationFailedReply;
import com.zshop.contract.catalogmanagement.reply.StockReservedReply;
import io.eventuate.tram.commands.consumer.CommandHandlers;
import io.eventuate.tram.sagas.participant.SagaCommandHandlersBuilder;
import io.eventuate.tram.commands.consumer.CommandMessage;
import io.eventuate.tram.messaging.common.Message;
import org.springframework.stereotype.Component;

import static io.eventuate.tram.commands.consumer.CommandHandlerReplyBuilder.withFailure;
import static io.eventuate.tram.commands.consumer.CommandHandlerReplyBuilder.withSuccess;

@Component
public class CatalogManagementCommandHandlers {

    private final CatalogApplicationService catalogApplicationService;
    private final MessagingProperties messagingProperties;

    public CatalogManagementCommandHandlers(CatalogApplicationService catalogApplicationService, MessagingProperties messagingProperties) {
        this.catalogApplicationService = catalogApplicationService;
        this.messagingProperties = messagingProperties;
    }

    public CommandHandlers commandHandlers() {
        return SagaCommandHandlersBuilder
                .fromChannel(messagingProperties.getListeningDestination())
                .onMessage(ReserveStockCommand.class, this::handleReserveStockCommand)
                .onMessage(ReleaseStockCommand.class, this::handleReleaseStockCommand)
                .build();
    }

    private Message handleReserveStockCommand(CommandMessage<ReserveStockCommand> commandMessage) {
        ReserveStockCommand reserveStockCommand = commandMessage.getCommand();

        try {
            StockReservation reservation =
                    catalogApplicationService.reserveStock(
                            reserveStockCommand.checkoutId(),
                            reserveStockCommand.itemId(),
                            reserveStockCommand.quantity()
                    );

            StockReservedReply reply =
                    new StockReservedReply(
                            reservation.getCheckoutId(),
                            reservation.getReservationId(),
                            reservation.getItemId(),
                            reservation.getQuantity()
                    );

            return withSuccess(reply);

        } catch (InsufficientStockException | ItemNotFoundException exception) {

            String reason;
            Integer availableQuantity;

            //si le test instanceof retourne true, la var stockException est automatiquement assignée
            if (exception instanceof InsufficientStockException stockException) {
                reason = "INSUFFICIENT_STOCK";
                availableQuantity = stockException.getAvailableQuantity();
            } else {
                reason = "ITEM_NOT_FOUND";
                availableQuantity = null;
            }

            return withFailure(new StockReservationFailedReply(
                    reserveStockCommand.checkoutId(),
                    reserveStockCommand.itemId(),
                    reserveStockCommand.quantity(),
                    availableQuantity,
                    reason
            ));
        }
    }

    private Message handleReleaseStockCommand(CommandMessage<ReleaseStockCommand> commandMessage) {
        ReleaseStockCommand command = commandMessage.getCommand();
        catalogApplicationService.releaseStock(command.checkoutId(), command.reservationId());

        return withSuccess(new StockReleasedReply(
                command.checkoutId(),
                command.reservationId())
        );
    }

}

