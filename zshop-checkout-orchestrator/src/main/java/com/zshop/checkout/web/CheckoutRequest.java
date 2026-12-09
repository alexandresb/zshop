package com.zshop.checkout.web;

import jakarta.validation.constraints.*;

import java.math.BigDecimal;

public record CheckoutRequest(

        @NotBlank
        @Size(min = 1, max = 255)
        String customerId,
        @NotNull
        @Positive
        Long itemId,
        @NotNull
        @Positive
        Integer quantity,
        @NotNull
        @Positive
        @Digits(integer = 17, fraction = 2)
        BigDecimal totalAmount
) {}
