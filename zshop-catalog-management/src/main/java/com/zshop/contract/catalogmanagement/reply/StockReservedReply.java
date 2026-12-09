package com.zshop.contract.catalogmanagement.reply;

import java.util.UUID;

public record StockReservedReply(
        UUID checkoutId,
        Long reservationId,
        Long itemId,
        Integer quantity
) {}
