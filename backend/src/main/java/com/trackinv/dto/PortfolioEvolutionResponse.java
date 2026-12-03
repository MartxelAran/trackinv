package com.trackinv.dto;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
public record PortfolioEvolutionResponse(LocalDate from, LocalDate to, List<Series> currencies, List<String> warnings) {
    public record Series(String currency, List<Point> points) { }
    public record Point(LocalDate date, BigDecimal netInvested, BigDecimal marketValue, BigDecimal gainLoss,
                        BigDecimal dividends, BigDecimal fees, int unvaluedPositions, boolean estimatedAmountsIncluded, boolean quantitiesComplete) { }
}
