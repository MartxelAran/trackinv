package com.trackinv.dto;

import com.trackinv.model.Portfolio;
import java.time.Instant;

public record PortfolioResponse(Long id, String name, String description, Instant createdAt) {
    public static PortfolioResponse from(Portfolio portfolio) {
        return new PortfolioResponse(portfolio.getId(), portfolio.getName(), portfolio.getDescription(), portfolio.getCreatedAt());
    }
}
