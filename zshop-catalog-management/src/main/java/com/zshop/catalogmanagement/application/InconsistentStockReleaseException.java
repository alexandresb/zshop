package com.zshop.catalogmanagement.application;

import java.util.UUID;

public class InconsistentStockReleaseException extends RuntimeException {
    private final UUID checkoutId;

    public InconsistentStockReleaseException(Long requestedReservationId, Long existingReservationId,UUID checkoutId) {

        super(
                """
                stock reservation %s: \
                does not match reservation %s \
                associated to checkout %s
                """
                .formatted(requestedReservationId, existingReservationId, checkoutId)
        );
        this.checkoutId = checkoutId;
    }

    public UUID getCheckoutId() {
        return checkoutId;
    }
}
