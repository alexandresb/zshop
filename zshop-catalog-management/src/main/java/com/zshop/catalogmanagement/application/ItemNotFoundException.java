package com.zshop.catalogmanagement.application;

public class ItemNotFoundException extends RuntimeException {

    private final Long itemId;

    public ItemNotFoundException(Long itemId) {
        super("Item not found: itemId=%s".formatted(itemId));
        this.itemId = itemId;
    }

    public Long getItemId() {
        return itemId;
    }
}
