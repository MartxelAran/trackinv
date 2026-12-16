package com.trackinv.dto;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.LocalDate;

public record ContributionRequest(@NotBlank @Size(max = 100) String name,
                                  @NotNull @DecimalMin("0.01") @Digits(integer = 16, fraction = 2) BigDecimal amount,
                                  @NotNull @Pattern(regexp = "[A-Z]{3}") String currency,
                                  @NotNull LocalDate startDate, LocalDate endDate, Long assetId) { }
