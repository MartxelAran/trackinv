package com.trackinv.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record ContributionResponse(String month, List<Row> plans, List<Totals> totals) {
    public record Row(Long id, String name, String currency, BigDecimal amount, LocalDate startDate,
                      LocalDate endDate, boolean active, LocalDate dueDate, String status,
                      Long transactionId, BigDecimal actualAmount, BigDecimal difference, Long assetId, boolean ready) { }
    public record Reminder(long count, LocalDate oldestDueDate, String name) { }
    public record Totals(String currency, BigDecimal planned, BigDecimal completed, BigDecimal pending) { }
}
