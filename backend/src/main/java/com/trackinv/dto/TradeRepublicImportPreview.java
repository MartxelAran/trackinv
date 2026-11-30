package com.trackinv.dto;

import java.util.List;

public record TradeRepublicImportPreview(
        String fileName,
        int sourceRows,
        int purchaseRows,
        int importableRows,
        int alreadyImportedRows,
        int savebackRowsSkipped,
        int migrationRowsSkipped,
        int otherRowsSkipped,
        List<TradeRepublicImportPreviewRow> rows
) {
}
