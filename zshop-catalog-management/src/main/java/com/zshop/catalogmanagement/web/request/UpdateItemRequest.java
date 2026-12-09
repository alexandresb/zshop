package com.zshop.catalogmanagement.web.request;

import jakarta.validation.constraints.*;

import java.math.BigDecimal;

//record utilisé pour un PATCH de modification des propriétés d'un item. seules les vals fournies sont appliquées
//les propriétés peuvent donc être null
public record UpdateItemRequest(
        @Size(max = 255)
        @Pattern(regexp = "(?s).*\\S.*", message = "name cannot be blank")
        String name,

        @Positive
        @Digits(integer = 17, fraction = 2)
        BigDecimal price,

        Integer stockAdjustment
) {
    @AssertTrue(message = "At least one item property must be provided")
    public boolean isAtLeastOnePropertyProvided() {
        return name != null || price != null || stockAdjustment != null;
    }
}
