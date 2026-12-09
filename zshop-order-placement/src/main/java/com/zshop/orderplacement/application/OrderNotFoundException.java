package com.zshop.orderplacement.application;

import java.util.UUID;

public class OrderNotFoundException extends RuntimeException {
    public OrderNotFoundException(Long orderId) {
        super("Order not found: orderId=%s".formatted(orderId));
    }

    public OrderNotFoundException(UUID checkoutId) {
        super("Order not found for checkoutId=%s".formatted(checkoutId));
    }
}
