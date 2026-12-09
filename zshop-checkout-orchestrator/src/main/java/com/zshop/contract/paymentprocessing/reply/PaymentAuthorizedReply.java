package com.zshop.contract.paymentprocessing.reply;

import java.util.UUID;

public record PaymentAuthorizedReply(Long paymentId, UUID checkoutId) {}
