package com.trackinv.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.util.List;

public record AllocationRequest(@NotNull @Pattern(regexp = "[A-Z]{3}") String currency,
                                @NotNull @Size(max = 1000) List<@NotNull @Valid Weight> weights) {
    public record Weight(@NotNull Long assetId,
                         @NotNull @DecimalMin("0") @DecimalMax("100")
                         @Digits(integer = 3, fraction = 2) BigDecimal percent) { }
}
