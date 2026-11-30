package com.trackinv.dto;

public record MyInvestorOrderPreviewRow(
        int rowNumber,
        String status,
        String orderDate,
        String isin,
        String estimatedAmount,
        String quantity,
        Long assetId,
        String assetName,
        boolean importable,
        boolean alreadyImported,
        String message
) {
}
