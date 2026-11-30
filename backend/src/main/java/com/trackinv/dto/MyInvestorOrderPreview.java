package com.trackinv.dto;

import java.util.List;

public record MyInvestorOrderPreview(
        String fileName,
        int totalRows,
        int importableRows,
        int skippedRows,
        List<MyInvestorOrderPreviewRow> rows
) {
}
