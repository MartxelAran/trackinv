package com.trackinv.dto;

import com.trackinv.model.AssetType;

import java.time.LocalDateTime;

public record AssetResponse(
        Long id,
        String name,
        String identifier,
        String marketSymbol,
        AssetType assetType,
        String platform,
        String currency,
        LocalDateTime createdAt
) {
}
