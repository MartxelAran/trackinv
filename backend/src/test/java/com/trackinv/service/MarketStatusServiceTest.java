package com.trackinv.service;

import com.trackinv.model.*;
import com.trackinv.repository.*;
import org.junit.jupiter.api.Test;
import java.time.*;
import java.math.BigDecimal;
import java.util.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class MarketStatusServiceTest {
    @Test void readsScopedCacheWithoutFetchingHistoryAndDistinguishesCoverage() {
        var context = mock(PortfolioContext.class); var assets = mock(AssetRepository.class);
        var prices = mock(MarketDailyPriceRepository.class); var metadata = mock(MarketSymbolMetadataRepository.class);
        when(context.id()).thenReturn(10L);
        Asset none = asset(null), fresh = asset("SPY"), old = asset("EEM"), denied = asset("0P0001CJGW:OTC"), unknown = asset("TEST");
        when(assets.findAllByPortfolioId(10L)).thenReturn(List.of(none, fresh, old, denied, unknown));
        var recent = new MarketSymbolMetadata("SPY", "Public name", "NYSE", "USD", LocalDateTime.now());
        recent.setLastError("Se conserva la caché tras un límite de consultas."); recent.setHistoryWarning("Advertencia de calidad.");
        when(metadata.findById("SPY")).thenReturn(Optional.of(recent));
        when(prices.findFirstBySymbolAndCurrencyOrderByPriceDateDesc("SPY", "USD")).thenReturn(Optional.of(price("SPY", LocalDate.now())));
        when(prices.findFirstBySymbolOrderByPriceDateDesc("EEM")).thenReturn(Optional.of(price("EEM", LocalDate.now().minusDays(8))));
        var restricted = new MarketSymbolMetadata("0P0001CJGW:OTC", "Fund", "OTC", "USD", LocalDateTime.now());
        restricted.setLastError("El histórico requiere otro plan.");
        when(metadata.findById("0P0001CJGW:OTC")).thenReturn(Optional.of(restricted));
        var result = new MarketStatusService(context, assets, prices, metadata).list();
        assertThat(result).extracting(row -> row.status()).containsExactly("NO_REFERENCE", "CURRENT", "STALE", "ERROR", "NOT_FETCHED");
        assertThat(result.get(1).lastError()).contains("caché"); assertThat(result.get(1).warnings()).contains("Advertencia de calidad.");
        verify(prices, never()).findBySymbolOrderByPriceDateAsc(any()); verify(metadata, never()).save(any());
    }
    @Test void futurePriceIsNotReportedAsRecent() {
        var context = mock(PortfolioContext.class); var assets = mock(AssetRepository.class);
        var prices = mock(MarketDailyPriceRepository.class); var metadata = mock(MarketSymbolMetadataRepository.class);
        when(context.id()).thenReturn(10L); when(assets.findAllByPortfolioId(10L)).thenReturn(List.of(asset("SPY")));
        when(prices.findFirstBySymbolOrderByPriceDateDesc("SPY")).thenReturn(Optional.of(price("SPY", LocalDate.now().plusDays(1))));
        assertThat(new MarketStatusService(context, assets, prices, metadata).list().getFirst().status()).isEqualTo("STALE");
    }
    private Asset asset(String symbol) { var asset = new Asset(); asset.setName("Private asset"); asset.setPlatform("Broker"); asset.setMarketSymbol(symbol); return asset; }
    private MarketDailyPrice price(String symbol, LocalDate date) { return new MarketDailyPrice(symbol, date, "USD", BigDecimal.TEN, LocalDateTime.now()); }
}
