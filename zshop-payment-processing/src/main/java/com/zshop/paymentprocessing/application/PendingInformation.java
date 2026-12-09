package com.zshop.paymentprocessing.application;

import com.zshop.paymentprocessing.domain.PaymentStatus;

import java.util.UUID;

public record PendingInformation(long paymentId,
                                 UUID checkoutId,
                                 PaymentStatus paymentStatus,
                                 String redirectUrl,
                                 String failureReason) {}
