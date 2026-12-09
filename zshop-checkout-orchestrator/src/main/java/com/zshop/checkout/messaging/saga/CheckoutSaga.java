package com.zshop.checkout.messaging.saga;

import com.zshop.checkout.messaging.CatalogManagementServiceProxy;
import com.zshop.checkout.messaging.InconsistentReplyException;
import com.zshop.checkout.messaging.OrderPlacementServiceProxy;
import com.zshop.checkout.messaging.PaymentProcessingServiceProxy;
import com.zshop.contract.catalogmanagement.command.ReleaseStockCommand;
import com.zshop.contract.catalogmanagement.command.ReserveStockCommand;
import com.zshop.contract.catalogmanagement.reply.StockReleasedReply;
import com.zshop.contract.catalogmanagement.reply.StockReservationFailedReply;
import com.zshop.contract.catalogmanagement.reply.StockReservedReply;
import com.zshop.contract.orderplacement.command.ApproveOrderCommand;
import com.zshop.contract.orderplacement.command.CreateOrderCommand;
import com.zshop.contract.orderplacement.command.RejectOrderCommand;
import com.zshop.contract.orderplacement.reply.OrderApprovedReply;
import com.zshop.contract.orderplacement.reply.OrderCreatedReply;
import com.zshop.contract.orderplacement.reply.OrderRejectedReply;
import com.zshop.contract.paymentprocessing.command.CreatePendingPaymentCommand;
import com.zshop.contract.paymentprocessing.reply.PaymentAuthorizedReply;
import com.zshop.contract.paymentprocessing.reply.PaymentCreationFailedReply;
import com.zshop.contract.paymentprocessing.reply.PaymentDeclinedReply;
import io.eventuate.tram.commands.consumer.CommandWithDestination;
import io.eventuate.tram.sagas.orchestration.SagaDefinition;
import io.eventuate.tram.sagas.simpledsl.SimpleSaga;
import org.springframework.stereotype.Component;

import java.util.Objects;
import java.util.UUID;

@Component
public class CheckoutSaga implements SimpleSaga<CheckoutSagaData> {

    private final OrderPlacementServiceProxy orderPlacementServiceProxy;
    private final CatalogManagementServiceProxy catalogManagementServiceProxy;
    private final PaymentProcessingServiceProxy paymentProcessingServiceProxy;

    public CheckoutSaga(
            OrderPlacementServiceProxy orderPlacementServiceProxy,
            CatalogManagementServiceProxy catalogManagementServiceProxy,
            PaymentProcessingServiceProxy paymentProcessingServiceProxy
    ) {
        this.orderPlacementServiceProxy = orderPlacementServiceProxy;
        this.catalogManagementServiceProxy = catalogManagementServiceProxy;
        this.paymentProcessingServiceProxy = paymentProcessingServiceProxy;
    }

    @Override
    public SagaDefinition<CheckoutSagaData> getSagaDefinition() {
        return step()
                .invokeParticipant(this::createOrder)
                .onReply(OrderCreatedReply.class, this::handleOrderCreated)
                .withCompensation(this::compensateOrder)

                .step()
                .invokeParticipant(this::reserveStock)
                .onReply(StockReservedReply.class, this::handleStockReserved)
                .onReply(StockReservationFailedReply.class,
                        this::handleStockReservationFailed)
                .withCompensation(this::compensateStock)
                .onReply(StockReleasedReply.class,
                        this::handleCompensatedStockReleased)

                .step()
                .invokeParticipant(this::createPendingPayment)
                .onReply(PaymentCreationFailedReply.class,
                        this::handlePaymentCreationFailed)
                .onReply(PaymentAuthorizedReply.class,
                        this::handlePaymentAuthorized)
                .onReply(PaymentDeclinedReply.class,
                        this::handlePaymentDeclined)

                .step()
                .invokeParticipant(this::isPaymentAuthorized,
                        this::approveOrder)
                .onReply(OrderApprovedReply.class, this::handleOrderApproved)

                .step()
                .invokeParticipant(this::isPaymentDeclined,
                        this::releaseStock)
                .onReply(StockReleasedReply.class, this::handleStockReleased)

                .step()
                .invokeParticipant(this::isPaymentDeclined,
                        this::rejectOrder)
                .onReply(OrderRejectedReply.class, this::handleOrderRejected)

                .build();
    }


    // -------------------------------------------------
    // 1. CreateOrder + compensation
    // -------------------------------------------------

    private CommandWithDestination createOrder(CheckoutSagaData data) {
        return orderPlacementServiceProxy.createOrder(
                new CreateOrderCommand(
                        data.getCheckoutId(),
                        data.getCustomerId(),
                        data.getTotalAmount()
                )
        );
    }

    private void handleOrderCreated(CheckoutSagaData data, OrderCreatedReply reply) {
        validateCheckoutId(data, reply.checkoutId());
        validatePositiveId("orderId", reply.orderId());

        data.setOrderId(reply.orderId());

    }

    private CommandWithDestination compensateOrder(CheckoutSagaData data) {
        return orderPlacementServiceProxy.rejectOrder(
                new RejectOrderCommand(
                        data.getOrderId(),
                        data.getCheckoutId(),
                        data.getFailureReason()
                )
        );
    }

    // -------------------------------------------------
    // 2. ReserveStock + compensation
    // -------------------------------------------------

    private CommandWithDestination reserveStock(CheckoutSagaData data) {
        return catalogManagementServiceProxy.reserveStock(
                new ReserveStockCommand(
                        data.getCheckoutId(),
                        data.getItemId(),
                        data.getQuantity()
                )
        );
    }

    private void handleStockReserved(CheckoutSagaData data, StockReservedReply reply) {
        validateCheckoutId(data, reply.checkoutId());
        validateEquals("itemId", data.getItemId(), reply.itemId());
        validateEquals("quantity", data.getQuantity(), reply.quantity());

        validatePositiveId("reservationId", reply.reservationId());

        data.setStockReservationId(reply.reservationId());
    }

    private void handleStockReservationFailed(CheckoutSagaData data, StockReservationFailedReply reply) {
        validateCheckoutId(data, reply.checkoutId());
        validateEquals("itemId", data.getItemId(), reply.itemId());
        validateEquals("quantity", data.getQuantity(), reply.requestedQuantity());

        validateFailureReason(reply.reason());

        data.setFailureReason(reply.reason());
    }

    private CommandWithDestination compensateStock(CheckoutSagaData data) {
        return catalogManagementServiceProxy.releaseStock(
                new ReleaseStockCommand(
                        data.getCheckoutId(),
                        data.getStockReservationId()
                )
        );
    }

    private void handleCompensatedStockReleased(CheckoutSagaData data, StockReleasedReply reply) {
        validateCheckoutId(data, reply.checkoutId());
        validateEquals("reservationId",
                data.getStockReservationId(), reply.reservationId());
    }

    // -------------------------------------------------
    // 3. CreatePendingPayment : reply différée
    // -------------------------------------------------

    private CommandWithDestination createPendingPayment(CheckoutSagaData data) {
        return paymentProcessingServiceProxy.initiatePaymentProcessing(
                new CreatePendingPaymentCommand(
                        data.getCheckoutId(),
                        data.getTotalAmount()
                )
        );
    }

    private void handlePaymentCreationFailed(CheckoutSagaData data, PaymentCreationFailedReply reply) {
        validateCheckoutId(data, reply.checkoutId());

        validateFailureReason(reply.reason());

        data.setFailureReason(reply.reason());
    }

    private void handlePaymentAuthorized(CheckoutSagaData data, PaymentAuthorizedReply reply) {
        validateCheckoutId(data, reply.checkoutId());

        validatePositiveId("paymentId", reply.paymentId());

        data.setPaymentId(reply.paymentId());
        data.setPaymentOutcome(PaymentOutcome.AUTHORIZED);
    }

    private void handlePaymentDeclined(CheckoutSagaData data, PaymentDeclinedReply reply) {
        validateCheckoutId(data, reply.checkoutId());

        validatePositiveId("paymentId", reply.paymentId());
        validateFailureReason(reply.reason());

        data.setPaymentId(reply.paymentId());
        data.setPaymentOutcome(PaymentOutcome.DECLINED);
        data.setFailureReason(reply.reason());
    }

    // -------------------------------------------------
    // 4. Branche AUTHORIZED
    // -------------------------------------------------

    private boolean isPaymentAuthorized(CheckoutSagaData data) {
        return data.getPaymentOutcome() == PaymentOutcome.AUTHORIZED;
    }

    private CommandWithDestination approveOrder(CheckoutSagaData data) {
        return orderPlacementServiceProxy.approveOrder(
                new ApproveOrderCommand(
                        data.getOrderId(),
                        data.getCheckoutId()
                )
        );
    }

    private void handleOrderApproved(CheckoutSagaData data, OrderApprovedReply reply) {
        validateCheckoutId(data, reply.checkoutId());
        validateEquals("orderId", data.getOrderId(), reply.orderId());
    }

    // -------------------------------------------------
    // 5. Branche DECLINED : ReleaseStock
    // -------------------------------------------------

    private boolean isPaymentDeclined(CheckoutSagaData data) {
        return data.getPaymentOutcome() == PaymentOutcome.DECLINED;
    }

    private CommandWithDestination releaseStock(CheckoutSagaData data) {
        return catalogManagementServiceProxy.releaseStock(
                new ReleaseStockCommand(
                        data.getCheckoutId(),
                        data.getStockReservationId()
                )
        );
    }

    private void handleStockReleased(CheckoutSagaData data, StockReleasedReply reply) {
        validateCheckoutId(data, reply.checkoutId());
        validateEquals("reservationId", data.getStockReservationId(), reply.reservationId());
    }

    // -------------------------------------------------
    // 6. Branche DECLINED : RejectOrder
    // -------------------------------------------------

    private CommandWithDestination rejectOrder(CheckoutSagaData data) {
        return orderPlacementServiceProxy.rejectOrder(
                new RejectOrderCommand(
                        data.getOrderId(),
                        data.getCheckoutId(),
                        data.getFailureReason()
                )
        );
    }

    private void handleOrderRejected(CheckoutSagaData data, OrderRejectedReply reply) {
        validateCheckoutId(data, reply.checkoutId());
        validateEquals("orderId", data.getOrderId(), reply.orderId());
        validateEquals("reason", data.getFailureReason(), reply.reason());
    }

    // -------------------------------------------------
    // Vérifications de cohérence des replies
    // -------------------------------------------------

    private void validateCheckoutId(CheckoutSagaData data, UUID replyCheckoutId) {
        validateEquals("checkoutId", data.getCheckoutId(), replyCheckoutId);
    }

    private void validateEquals(String field, Object expected, Object actual) {
        if (!Objects.equals(expected, actual)) {
            throw new InconsistentReplyException(
                    "Inconsistent %s: expected=%s, actual=%s"
                            .formatted(field, expected, actual)
            );
        }
    }

    private void validatePositiveId(String field, Long id) {
        if (id == null || id <= 0) {
            throw new InconsistentReplyException(
                    "Invalid %s in reply: %s".formatted(field, id)
            );
        }
    }

    private void validateFailureReason(String reason) {
        if (reason == null || reason.isBlank()) {
            throw new InconsistentReplyException(
                    "Missing failure reason in reply"
            );
        }
    }
}
