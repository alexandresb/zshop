package com.zshop.orderplacement.messaging;

import com.zshop.contract.orderplacement.command.ApproveOrderCommand;
import com.zshop.contract.orderplacement.command.CreateOrderCommand;
import com.zshop.contract.orderplacement.command.RejectOrderCommand;
import com.zshop.contract.orderplacement.reply.OrderApprovedReply;
import com.zshop.contract.orderplacement.reply.OrderCreatedReply;
import io.eventuate.tram.sagas.participant.SagaCommandHandlersBuilder;
import com.zshop.contract.orderplacement.reply.OrderRejectedReply;
import com.zshop.orderplacement.application.OrderApplicationService;
import com.zshop.orderplacement.config.MessagingProperties;
import com.zshop.orderplacement.domain.Order;
import io.eventuate.tram.commands.consumer.CommandHandlerReplyBuilder;
import io.eventuate.tram.commands.consumer.CommandHandlers;
import io.eventuate.tram.commands.consumer.CommandMessage;
import io.eventuate.tram.messaging.common.Message;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.UUID;


@Component
public class OrderPlacementCommandHandlers {

    private  final OrderApplicationService orderApplicationService;
    private final MessagingProperties messagingProperties;

    public OrderPlacementCommandHandlers(OrderApplicationService orderApplicationService, MessagingProperties messagingProperties) {
        this.orderApplicationService = orderApplicationService;
        this.messagingProperties = messagingProperties;
    }

 //construction de l'annuaire (liste) des méthodes handlers prenant en charge les commandes reçues par ce service
    public CommandHandlers commandHandlers() {
        return SagaCommandHandlersBuilder
                .fromChannel(messagingProperties.getListeningDestination())
                .onMessage(CreateOrderCommand.class, this::handleCreateOrderCommand)
                .onMessage(RejectOrderCommand.class, this::handleRejectOrderCommand)
                .onMessage(ApproveOrderCommand.class, this::handleApproveOrderCommand)
                .build();
    }

    //prise en charge des commandes CreateOrderCommand
    private Message handleCreateOrderCommand(CommandMessage<CreateOrderCommand> createOrderCommandMessage) {
        CreateOrderCommand createOrderCommand = createOrderCommandMessage.getCommand();
        UUID checkoutId =  createOrderCommand.checkoutId();
        String customerId = createOrderCommand.customerId();
        BigDecimal totalAmount = createOrderCommand.totalAmount();

       Order createdOrder = orderApplicationService.createOrder(checkoutId, customerId, totalAmount);

       OrderCreatedReply orderCreatedReply=  new OrderCreatedReply(createdOrder.getId(), createdOrder.getCheckoutId());
       return CommandHandlerReplyBuilder.withSuccess(orderCreatedReply);
    }

    private Message handleRejectOrderCommand(CommandMessage<RejectOrderCommand> rejectOrderCommandMessage) {

        RejectOrderCommand rejectOrderCommand = rejectOrderCommandMessage.getCommand();
        UUID checkoutId =rejectOrderCommand.checkoutId();
        Long orderId = rejectOrderCommand.orderId();
        String reason = rejectOrderCommand.reason();

        Order rejectedOrder = orderApplicationService.rejectOrder(orderId, checkoutId, reason);

        OrderRejectedReply orderRejectedReply = new OrderRejectedReply(
                rejectedOrder.getId(),
                rejectedOrder.getCheckoutId(),
                rejectedOrder.getRejectionReason());
        return CommandHandlerReplyBuilder.withSuccess(orderRejectedReply);
    }

    private Message handleApproveOrderCommand(CommandMessage<ApproveOrderCommand> approveOrderCommandMessage) {
        ApproveOrderCommand approveOrderCommand = approveOrderCommandMessage.getCommand();
        Order approvedOrder = orderApplicationService.approveOrder(
                approveOrderCommand.orderId(),
                approveOrderCommand.checkoutId());

        OrderApprovedReply orderApprovedReply = new OrderApprovedReply(approvedOrder.getId(), approvedOrder.getCheckoutId());
        return CommandHandlerReplyBuilder.withSuccess(orderApprovedReply);
    }
}
