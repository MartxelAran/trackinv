package com.trackinv.dto;

import java.time.LocalDate;
import java.util.List;

public record MarketReferenceResponse(String marketSymbol, String currency, LocalDate latestDate,
                                      List<String> warnings) { }
