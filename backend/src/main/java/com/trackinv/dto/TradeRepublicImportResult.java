package com.trackinv.dto;

public record TradeRepublicImportResult(
        int importedRows,
        int createdAssets,
        int skippedRows
) {
}
