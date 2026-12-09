package com.zshop.contract.catalogmanagement.reply;

import java.util.UUID;

public record StockReservationFailedReply(
        UUID checkoutId,
        Long itemId,
        Integer requestedQuantity,
        Integer availableQuantity,
        String reason
) {}
