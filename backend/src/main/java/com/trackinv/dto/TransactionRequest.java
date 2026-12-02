package com.trackinv.dto;

import com.trackinv.model.TransactionType;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;

public record TransactionRequest(
        @NotNull Long assetId,
        @NotNull TransactionType type,
        @NotNull LocalDate date,
        @NotNull LocalTime time,
        @DecimalMin(value = "0", inclusive = false)
        @Digits(integer = 12, fraction = 8) BigDecimal quantity,
        @DecimalMin(value = "0", inclusive = false)
        @Digits(integer = 12, fraction = 8) BigDecimal unitPrice,
        @DecimalMin("0")
        @Digits(integer = 18, fraction = 2) BigDecimal fees,
        @DecimalMin("0")
        @Digits(integer = 18, fraction = 2) BigDecimal taxes,
        @DecimalMin(value = "0", inclusive = false)
        @Digits(integer = 18, fraction = 2) BigDecimal amount,
        @Size(max = 1000) String notes,
        Boolean totalAmountEstimated,
        Boolean dateIsOrderDate
) {
    public TransactionRequest(Long assetId, com.trackinv.model.TransactionType type, LocalDate date, LocalTime time,
                              BigDecimal quantity, BigDecimal unitPrice, BigDecimal fees, BigDecimal taxes,
                              BigDecimal amount, String notes) {
        this(assetId, type, date, time, quantity, unitPrice, fees, taxes, amount, notes, null, null);
    }
}
