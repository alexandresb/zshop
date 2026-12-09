package com.zshop.catalogmanagement.web.response;

import com.zshop.catalogmanagement.domain.Item;

import java.math.BigDecimal;

public record ItemResponse(Long itemId, String name, BigDecimal price, Integer availableQuantity) {
    public static ItemResponse from(Item item) {
        return new ItemResponse(
                item.getId(),
                item.getName(),
                item.getPrice(),
                item.getAvailableQuantity());
    }
}

