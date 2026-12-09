package com.zshop.orderplacement.application;

import com.zshop.orderplacement.domain.OrderStatus;

import java.util.UUID;

public record OrderInformation(
        Long orderId,
        UUID checkoutId,
        OrderStatus status,
        String rejectionReason
) {}
