package com.trackinv.service;

import com.trackinv.dto.MarketStatusResponse;
import com.trackinv.model.MarketDailyPrice;
import com.trackinv.repository.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDate;
import java.util.*;

@Service
public class MarketStatusService {
    private final PortfolioContext context;
    private final AssetRepository assets;
    private final MarketDailyPriceRepository prices;
    private final MarketSymbolMetadataRepository metadata;
    public MarketStatusService(PortfolioContext context, AssetRepository assets, MarketDailyPriceRepository prices,
                               MarketSymbolMetadataRepository metadata) {
        this.context = context; this.assets = assets; this.prices = prices; this.metadata = metadata;
    }
    @Transactional(readOnly = true)
    public List<MarketStatusResponse> list() {
        return assets.findAllByPortfolioId(context.id()).stream().map(asset -> {
            String symbol = asset.getMarketSymbol();
            if (symbol == null || symbol.isBlank()) return new MarketStatusResponse(asset.getId(), asset.getName(), asset.getPlatform(),
                    null, "NO_REFERENCE", null, null, null, null, null, List.of());
            String normalized = symbol.trim().toUpperCase(Locale.ROOT);
            var meta = metadata.findById(normalized).orElse(null);
            MarketDailyPrice latest = (meta == null || meta.getCurrency() == null
                    ? prices.findFirstBySymbolOrderByPriceDateDesc(normalized)
                    : prices.findFirstBySymbolAndCurrencyOrderByPriceDateDesc(normalized, meta.getCurrency())).orElse(null);
            String error = meta == null ? null : meta.getLastError();
            List<String> warnings = new ArrayList<>();
            warnings.add("Referencia de mercado: las valoraciones de Trackinv son estimaciones, no el valor oficial del producto.");
            if (meta != null && meta.getHistoryWarning() != null) warnings.add(meta.getHistoryWarning());
            if (latest != null && latest.getPriceDate().isAfter(LocalDate.now())) warnings.add("El proveedor ha comunicado una fecha futura; revisa la referencia.");
            String status = latest == null ? error == null ? "NOT_FETCHED" : "ERROR"
                    : latest.getPriceDate().isBefore(LocalDate.now().minusDays(7)) || latest.getPriceDate().isAfter(LocalDate.now()) ? "STALE" : "CURRENT";
            return new MarketStatusResponse(asset.getId(), asset.getName(), asset.getPlatform(), symbol, status,
                    latest == null ? null : latest.getPriceDate(), latest == null ? null : latest.getCurrency(),
                    meta == null ? null : meta.getLastAttemptAt(), latest == null ? null : latest.getFetchedAt(), error, warnings);
        }).toList();
    }
}
