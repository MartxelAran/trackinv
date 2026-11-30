package com.trackinv.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public record MarketPricePoint(LocalDate date, BigDecimal close) {
}
