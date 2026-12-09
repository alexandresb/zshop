package com.zshop.paymentprocessing.web.request;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;

public record PaymentWebhookRequest(
        @NotNull PaymentWebhookStatus status,
        String reason) {
    @AssertTrue(message = "reason is required when status is DECLINED")
    public boolean isDeclinedReasonValid() {
        return status != PaymentWebhookStatus.DECLINED //true si le statut n'est pas DECLINED (donc AUTHORIZED
                || reason != null && !reason.isBlank(); //ou si la raison est renseignée
    }
}
