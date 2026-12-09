package com.zshop.contract.orderplacement.reply;

import java.util.UUID;

public record OrderApprovalFailedReply(
        Long orderId,
        UUID checkoutId,
        String reason
) {
}
