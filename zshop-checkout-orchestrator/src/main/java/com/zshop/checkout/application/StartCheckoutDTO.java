package com.zshop.checkout.application;

import java.math.BigDecimal;

public record StartCheckoutDTO(
        String customerId,
        Long itemId,
        Integer quantity,
        BigDecimal totalAmount
) {}
