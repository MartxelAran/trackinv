package com.trackinv.dto;

public record TradeRepublicImportPreviewRow(
        int rowNumber,
        String dateTime,
        String name,
        String identifier,
        String quantity,
        String unitPrice,
        String totalAmount,
        String fees,
        String taxes,
        boolean assetExists,
        boolean alreadyImported,
        boolean importable,
        String message
) {
}
