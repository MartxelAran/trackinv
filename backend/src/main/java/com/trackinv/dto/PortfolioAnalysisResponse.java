package com.trackinv.dto;

import java.math.BigDecimal;
import java.util.List;
import java.time.LocalDate;

public record PortfolioAnalysisResponse(
        List<CurrencySummary> currencies,
        List<PositionAnalysis> positions,
        List<Breakdown> byAssetType,
        List<Breakdown> byPlatform
) {
    public record CurrencySummary(
            String currency,
            BigDecimal marketValue,
            BigDecimal purchases,
            BigDecimal saleProceeds,
            BigDecimal dividends,
            BigDecimal fees,
            BigDecimal gainLoss,
            BigDecimal simpleReturnPercent,
            int valuedPositions,
            int unvaluedPositions,
            boolean estimatedAmountsIncluded,
            boolean quantitiesComplete
    ) { }

    public record PositionAnalysis(
            Long assetId,
            String assetName,
            String assetType,
            String platform,
            String currency,
            BigDecimal quantity,
            BigDecimal estimatedUnitPrice,
            BigDecimal marketValue,
            BigDecimal purchases,
            BigDecimal saleProceeds,
            BigDecimal dividends,
            BigDecimal fees,
            BigDecimal gainLoss,
            boolean valued,
            boolean estimatedAmountsIncluded,
            boolean quantityComplete,
            LocalDate priceDate,
            List<String> valuationWarnings
    ) { }

    public record Breakdown(String currency, String category, BigDecimal marketValue, BigDecimal portfolioWeightPercent) { }
}
