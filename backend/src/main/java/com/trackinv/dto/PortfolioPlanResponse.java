package com.trackinv.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record PortfolioPlanResponse(Goal goal, List<Allocation> allocations) {
    public record Goal(BigDecimal amount, LocalDate date, String currency, BigDecimal netInvested,
                       boolean estimatedTransactions, BigDecimal progressPercent, BigDecimal remaining,
                       Long contributionMonths, BigDecimal monthlyContribution, boolean overdue,
                       BigDecimal estimatedMarketValue, boolean marketValueComplete) { }
    public record Allocation(String currency, boolean configured, boolean ready, BigDecimal totalValue,
                             List<String> warnings, List<Row> rows) { }
    public record Row(Long assetId, String name, String platform, BigDecimal targetPercent,
                      BigDecimal currentValue, BigDecimal currentPercent, BigDecimal deviationPoints,
                      BigDecimal targetValue, BigDecimal adjustment, LocalDate priceDate) { }
}
