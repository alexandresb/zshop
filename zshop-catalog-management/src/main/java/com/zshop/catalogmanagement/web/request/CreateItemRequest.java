package com.zshop.catalogmanagement.web.request;

import jakarta.validation.constraints.*;

import java.math.BigDecimal;

public record CreateItemRequest(
        @NotBlank @Size(max = 255) String name,
        @NotNull @Positive @Digits(integer = 17, fraction = 2) BigDecimal price,
        @NotNull @PositiveOrZero Integer initialQuantity) {}
