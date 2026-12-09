package com.zshop.orderplacement.application;

import java.util.UUID;

public class InconsistentOrderException extends RuntimeException {
    public InconsistentOrderException(Long orderId, UUID actualCheckoutId, UUID expectedCheckoutId) {
        super( "Order %s belongs to checkout %s, not checkout %s"
                .formatted(orderId, actualCheckoutId, expectedCheckoutId));
    }
}
