package com.trackinv.dto;

import java.math.BigDecimal;

public record PortfolioPositionResponse(
        Long assetId,
        String assetName,
        String platform,
        String currency,
        BigDecimal quantity,
        BigDecimal purchases,
        BigDecimal saleProceeds,
        BigDecimal netInvested,
        boolean quantityComplete,
        boolean estimatedAmountsIncluded
) {
}
