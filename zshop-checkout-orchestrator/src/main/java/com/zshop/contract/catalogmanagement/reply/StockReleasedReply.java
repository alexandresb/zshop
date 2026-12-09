package com.zshop.contract.catalogmanagement.reply;

import java.util.UUID;

public record StockReleasedReply(UUID checkoutId, Long reservationId) { }
