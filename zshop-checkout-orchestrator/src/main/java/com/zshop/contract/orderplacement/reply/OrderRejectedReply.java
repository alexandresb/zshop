package com.zshop.contract.orderplacement.reply;

import java.util.UUID;

public record OrderRejectedReply(Long orderId, UUID checkoutId, String reason) {
}
