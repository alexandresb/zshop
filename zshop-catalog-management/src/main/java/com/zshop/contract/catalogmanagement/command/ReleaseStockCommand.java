package com.zshop.contract.catalogmanagement.command;

import io.eventuate.tram.commands.common.Command;

import java.util.UUID;

public record ReleaseStockCommand(UUID checkoutId, Long reservationId) implements Command { }
