package com.trackinv.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public record MarketStatusResponse(Long assetId, String name, String platform, String marketSymbol,
                                    String status, LocalDate priceDate, String sourceCurrency,
                                    LocalDateTime lastAttempt, LocalDateTime fetchedAt,
                                    String lastError, List<String> warnings) { }
