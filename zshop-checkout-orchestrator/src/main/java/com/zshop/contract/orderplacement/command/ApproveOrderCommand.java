package com.zshop.contract.orderplacement.command;

import io.eventuate.tram.commands.common.Command;

import java.util.UUID;

public record ApproveOrderCommand(
        Long orderId,
        UUID checkoutId
) implements Command {}
