package com.trackinv.dto;

import java.time.LocalDate;
import java.util.List;

public record InversisImportPreview(String fileName, int totalRows, int readyRows, int possibleDuplicateRows,
                                    int alreadyImportedRows, int invalidRows, int unsupportedRows, int newAssets,
                                    List<Row> rows) {
    public enum Status { READY, POSSIBLE_DUPLICATE, ALREADY_IMPORTED, ERROR, UNSUPPORTED, REPEATED_IN_FILE }
    public record Row(int rowNumber, String operationId, String operation, LocalDate date, LocalDate settlementDate,
                      String isin, String name, String currency, String quantity, String unitPrice, String totalAmount,
                      String calculatedAmount, String difference,
                      Long assetId, Status status, String message, String warning, List<Match> matches) { }
    public record Match(Long transactionId, LocalDate date, String quantity, String totalAmount,
                        boolean estimated, boolean orderDate) { }
}
