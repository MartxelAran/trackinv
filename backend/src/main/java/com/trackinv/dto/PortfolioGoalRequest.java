package com.trackinv.dto;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.LocalDate;

public record PortfolioGoalRequest(
        @DecimalMin("0.01") @Digits(integer = 16, fraction = 2) BigDecimal amount,
        LocalDate date,
        @NotNull @Pattern(regexp = "[A-Z]{3}") String currency) { }
