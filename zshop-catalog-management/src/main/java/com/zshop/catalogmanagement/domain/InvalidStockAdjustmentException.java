package com.zshop.catalogmanagement.domain;

/**
 * L'ajustement demandé ne peut pas être appliqué à la quantité disponible.
 */
public class InvalidStockAdjustmentException extends RuntimeException {

    public InvalidStockAdjustmentException(Long itemId, int availableQuantity, int adjustment) {
        super("Invalid stock adjustment: itemId=%s, available=%s, adjustment=%s"
                .formatted(itemId, availableQuantity, adjustment));
    }
}
