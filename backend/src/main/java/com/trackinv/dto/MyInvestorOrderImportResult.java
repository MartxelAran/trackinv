package com.trackinv.dto;

public record MyInvestorOrderImportResult(
        int importedRows,
        int skippedRows
) {
}
