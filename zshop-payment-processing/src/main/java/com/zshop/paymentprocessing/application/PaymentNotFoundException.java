package com.zshop.paymentprocessing.application;

public class PaymentNotFoundException extends RuntimeException {
    public PaymentNotFoundException(Long paymentId) {
        super("Payment %s not found".formatted(paymentId));
    }
}
