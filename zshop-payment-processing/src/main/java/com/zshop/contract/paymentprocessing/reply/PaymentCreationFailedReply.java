
package com.zshop.contract.paymentprocessing.reply;

import java.util.UUID;

public record PaymentCreationFailedReply(UUID checkoutId, String reason) {}

