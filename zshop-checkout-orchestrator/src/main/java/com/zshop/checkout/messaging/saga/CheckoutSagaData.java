
package com.zshop.checkout.messaging.saga;

import java.math.BigDecimal;
import java.util.UUID;

// Etat de la saga géré par ETS = représentation de la saga
public class CheckoutSagaData {

    private UUID checkoutId;
    private String customerId;
    private Long itemId;
    private Integer quantity;
    private BigDecimal totalAmount;

    private Long orderId;
    private Long stockReservationId;
    private Long paymentId;

    private PaymentOutcome paymentOutcome;
    private String failureReason;

    public CheckoutSagaData() {
    }

    public CheckoutSagaData(
            UUID checkoutId,
            String customerId,
            Long itemId,
            Integer quantity,
            BigDecimal totalAmount
    ) {
        this.checkoutId = checkoutId;
        this.customerId = customerId;
        this.itemId = itemId;
        this.quantity = quantity;
        this.totalAmount = totalAmount;
    }

    public UUID getCheckoutId() {
        return checkoutId;
    }

    public void setCheckoutId(UUID checkoutId) {
        this.checkoutId = checkoutId;
    }

    public String getCustomerId() {
        return customerId;
    }

    public void setCustomerId(String customerId) {
        this.customerId = customerId;
    }

    public Long getItemId() {
        return itemId;
    }

    public void setItemId(Long itemId) {
        this.itemId = itemId;
    }

    public Integer getQuantity() {
        return quantity;
    }

    public void setQuantity(Integer quantity) {
        this.quantity = quantity;
    }

    public BigDecimal getTotalAmount() {
        return totalAmount;
    }

    public void setTotalAmount(BigDecimal totalAmount) {
        this.totalAmount = totalAmount;
    }

    public Long getOrderId() {
        return orderId;
    }

    public void setOrderId(Long orderId) {
        this.orderId = orderId;
    }

    public Long getStockReservationId() {
        return stockReservationId;
    }

    public void setStockReservationId(Long stockReservationId) {
        this.stockReservationId = stockReservationId;
    }

    public Long getPaymentId() {
        return paymentId;
    }

    public void setPaymentId(Long paymentId) {
        this.paymentId = paymentId;
    }

    public PaymentOutcome getPaymentOutcome() {
        return paymentOutcome;
    }

    public void setPaymentOutcome(PaymentOutcome paymentOutcome) {
        this.paymentOutcome = paymentOutcome;
    }

    public String getFailureReason() {
        return failureReason;
    }

    public void setFailureReason(String failureReason) {
        this.failureReason = failureReason;
    }
}

