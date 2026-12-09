package com.zshop.contract.orderplacement.reply;

import java.util.UUID;

public record OrderCreatedReply(Long orderId, UUID checkoutId) {
}
