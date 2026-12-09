package com.zshop.catalogmanagement.domain;

//définition d'une exception métier dont le déclenchement entraine une réponse StockReservationFailed Reply
public class InsufficientStockException extends RuntimeException {

    private final Long itemId;
    private final Integer availableQuantity;
    private final Integer requestedQuantity;

    public InsufficientStockException(
            Long itemId,
            Integer availableQuantity,
            Integer requestedQuantity
    ) {
        super(
                "Insufficient stock for item %s: available=%s, requested=%s"
                        .formatted(
                                itemId,
                                availableQuantity,
                                requestedQuantity
                        )
        );

        this.itemId = itemId;
        this.availableQuantity = availableQuantity;
        this.requestedQuantity = requestedQuantity;
    }

    public Long getItemId() {
        return itemId;
    }

    public Integer getAvailableQuantity() {
        return availableQuantity;
    }

    public Integer getRequestedQuantity() {
        return requestedQuantity;
    }
}
