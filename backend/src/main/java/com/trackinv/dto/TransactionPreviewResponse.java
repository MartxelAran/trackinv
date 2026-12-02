package com.trackinv.dto;

import com.trackinv.model.TransactionType;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;

// Strings preserve every decimal digit when the browser displays the confirmation.
public record TransactionPreviewResponse(
        Long assetId, String assetName, TransactionType type, LocalDate date, LocalTime time,
        String quantity, String unitPrice, String fees, String taxes, String totalAmount,
        boolean totalAmountEstimated, boolean dateIsOrderDate, String notes
) {
    public static TransactionPreviewResponse from(TransactionResponse response) {
        return new TransactionPreviewResponse(response.assetId(), response.assetName(), response.type(),
                response.date(), response.time(), decimal(response.quantity()), decimal(response.unitPrice()),
                decimal(response.fees()), decimal(response.taxes()), decimal(response.totalAmount()),
                response.totalAmountEstimated(), response.dateIsOrderDate(), response.notes());
    }

    private static String decimal(BigDecimal value) {
        return value == null ? null : value.toPlainString();
    }
}
