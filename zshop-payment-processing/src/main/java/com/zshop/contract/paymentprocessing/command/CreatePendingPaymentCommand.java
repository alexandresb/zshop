package com.zshop.contract.paymentprocessing.command;

import io.eventuate.tram.commands.common.Command;

import java.math.BigDecimal;
import java.util.UUID;

public record CreatePendingPaymentCommand(
        UUID checkoutId,
        BigDecimal amount
) implements Command {}
