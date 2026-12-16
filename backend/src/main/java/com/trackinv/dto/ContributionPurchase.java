package com.trackinv.dto;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;

public record ContributionPurchase(
        @NotNull Long assetId, @NotNull LocalDate date, @NotNull LocalTime time,
        @NotNull @Positive @Digits(integer = 16, fraction = 2) BigDecimal amount,
        @Positive @Digits(integer = 12, fraction = 8) BigDecimal quantity,
        @Positive @Digits(integer = 12, fraction = 8) BigDecimal unitPrice,
        @NotNull @PositiveOrZero @Digits(integer = 16, fraction = 2) BigDecimal fees,
        @NotNull @PositiveOrZero @Digits(integer = 16, fraction = 2) BigDecimal taxes,
        Boolean confirmDifference) { }
