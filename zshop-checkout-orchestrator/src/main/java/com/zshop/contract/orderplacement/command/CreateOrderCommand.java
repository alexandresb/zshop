package com.zshop.contract.orderplacement.command;

import io.eventuate.tram.commands.common.Command;

import java.math.BigDecimal;
import java.util.UUID;

public record CreateOrderCommand(
        UUID checkoutId,
        String customerId,
        BigDecimal totalAmount
) implements Command {}
