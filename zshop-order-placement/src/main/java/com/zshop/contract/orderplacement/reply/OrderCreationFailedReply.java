package com.zshop.contract.orderplacement.reply;

import java.util.UUID;

public record OrderCreationFailedReply(UUID checkoutId, String reason) {
}
