package com.zshop.paymentprocessing.application;

import java.math.BigDecimal;
import java.util.UUID;

public class InconsistentPendingPaymentException extends RuntimeException {
    public InconsistentPendingPaymentException(
            UUID checkoutId,
            BigDecimal existingAmount,
            BigDecimal requestedAmount
    ) {
        super(
                """
                Inconsistent pending payment retry for checkoutId=%s: \
                existing amount=%s, requested amount=%s
                """.formatted(
                        checkoutId,
                        existingAmount,
                        requestedAmount
                )
        );
    }
}
