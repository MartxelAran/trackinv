package com.trackinv.dto;

import com.trackinv.model.TransactionType;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;

public record TransactionResponse(
        Long id,
        Long assetId,
        String assetName,
        TransactionType type,
        LocalDate date,
        LocalTime time,
        BigDecimal quantity,
        BigDecimal unitPrice,
        BigDecimal fees,
        BigDecimal taxes,
        BigDecimal totalAmount,
        boolean totalAmountEstimated,
        boolean dateIsOrderDate,
        String notes
) {
}
