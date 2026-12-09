package com.zshop.catalogmanagement.application;

import java.util.UUID;

/*
exception levée décrivant une incohérence si une 2e ReserveStockCommand portant un checkouId déjà traité mais une quantité ou un itemId
est reçue.
 */

public class InconsistentStockReservationException extends RuntimeException {

    private final UUID checkoutId;

    public InconsistentStockReservationException(
            UUID checkoutId,
            Long existingItemId,
            Integer existingQuantity,
            Long requestedItemId,
            Integer requestedQuantity
    ) {
        super(
                """
                Inconsistent stock reservation retry for checkoutId=%s: \
                existing itemId=%s, quantity=%s; \
                requested itemId=%s, quantity=%s
                """.formatted(
                        checkoutId,
                        existingItemId,
                        existingQuantity,
                        requestedItemId,
                        requestedQuantity
                )
        );

        this.checkoutId = checkoutId;
    }

    public UUID getCheckoutId() {
        return checkoutId;
    }
}
