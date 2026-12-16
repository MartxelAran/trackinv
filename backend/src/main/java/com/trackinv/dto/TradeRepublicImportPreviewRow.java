package com.trackinv.dto;

import com.trackinv.model.AssetType;

public record TradeRepublicImportPreviewRow(
        int rowNumber,
        String dateTime,
        String name,
        String identifier,
        AssetType assetType,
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
