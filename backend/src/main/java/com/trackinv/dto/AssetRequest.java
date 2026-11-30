package com.trackinv.dto;

import com.trackinv.model.AssetType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record AssetRequest(
        @NotBlank @Size(max = 255) String name,
        @Size(max = 100) String identifier,
        @NotNull AssetType assetType,
        @NotBlank @Size(max = 255) String platform,
        @NotBlank @Pattern(regexp = "[A-Z]{3}") String currency,
        @Size(max = 100) String marketSymbol
) {
}
