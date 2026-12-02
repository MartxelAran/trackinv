package com.trackinv.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record MarketHistoryResponse(
        String marketSymbol,
        String marketName,
        String exchange,
        String sourceCurrency,
        String currency,
        List<MarketPricePoint> prices,
        LocalDate latestDate,
        BigDecimal latestClose,
        BigDecimal dailyChange,
        BigDecimal dailyChangePercent,
        List<String> warnings
) {
}
