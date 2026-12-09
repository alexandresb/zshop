package com.zshop.contract.orderplacement.reply;

import java.util.UUID;

public record OrderRejectionFailedReply(
        Long orderId,
        UUID checkoutId,
        String reason
) {
}
