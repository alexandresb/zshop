package com.zshop.contract.orderplacement.command;

import io.eventuate.tram.commands.common.Command;

import java.util.UUID;

public record RejectOrderCommand(
        Long orderId,
        UUID checkoutId,
        String reason
) implements Command {}
