package com.zshop.paymentprocessing.application;

import com.zshop.paymentprocessing.domain.Payment;

public record PaymentTransition(Payment payment, boolean changed) {}
