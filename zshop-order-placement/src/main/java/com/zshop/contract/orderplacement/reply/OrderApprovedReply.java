package com.zshop.contract.orderplacement.reply;

import java.util.UUID;

public record OrderApprovedReply(Long orderId, UUID checkoutId) {
}
