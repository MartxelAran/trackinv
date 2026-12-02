package com.trackinv.dto;

import com.trackinv.model.AssetType;

public record MarketSymbolResponse(String symbol, String name, String exchange, String micCode,
                                   String currency, String instrumentType, String country,
                                   String marketSymbol, AssetType suggestedAssetType) { }
