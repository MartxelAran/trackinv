package com.trackinv.dto;

import java.math.BigDecimal;
import java.util.List;

public record PortfolioSummaryResponse(
        List<PortfolioPositionResponse> positions,
        List<CurrencyPortfolioTotals> totalsByCurrency
) {
    public record CurrencyPortfolioTotals(
            String currency,
            BigDecimal purchases,
            BigDecimal saleProceeds,
            BigDecimal netInvested
    ) {
    }
}
