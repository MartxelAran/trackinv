package com.trackinv.dto;
import java.math.BigDecimal;
import java.time.*;
public record WatchlistResponse(Long id, String name, String symbol, String currency, String notes,
                               LocalDate priceDate, BigDecimal latestClose, String priceCurrency, String warning, Instant createdAt) { }
