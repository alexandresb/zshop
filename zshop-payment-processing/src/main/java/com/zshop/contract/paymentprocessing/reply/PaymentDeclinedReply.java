package com.zshop.contract.paymentprocessing.reply;

import java.util.UUID;

public record PaymentDeclinedReply(Long paymentId,
                                   UUID checkoutId,
                                   String reason) {}
