package com.zshop.contract.catalogmanagement.command;

import io.eventuate.tram.commands.common.Command;

import java.util.UUID;

public record ReserveStockCommand(UUID checkoutId, Long itemId, Integer quantity) implements Command { }
