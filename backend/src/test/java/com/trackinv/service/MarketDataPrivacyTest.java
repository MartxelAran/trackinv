package com.trackinv.service;

import com.trackinv.model.*;
import com.trackinv.repository.*;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.anything;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;

class MarketDataPrivacyTest {
    @Test
    void sharedMarketCacheNeverReturnsPrivateLabelsFromAnotherPortfolio() {
        var assets = mock(AssetRepository.class);
        var prices = mock(MarketDailyPriceRepository.class);
        var metadata = mock(MarketSymbolMetadataRepository.class);
        var context = mock(PortfolioContext.class);
        when(context.id()).thenReturn(10L);
        Asset asset = new Asset(); asset.setName("Private family savings"); asset.setMarketSymbol("AAA"); asset.setCurrency("USD");
        when(assets.findByIdAndPortfolioId(1L, 10L)).thenReturn(Optional.of(asset));
        when(prices.findBySymbolOrderByPriceDateAsc("AAA")).thenReturn(List.of(
                new MarketDailyPrice("AAA", LocalDate.now(), "USD", BigDecimal.TEN, LocalDateTime.now())));
        var cachedMetadata = new MarketSymbolMetadata("AAA", "Another user's private label", "NASDAQ", "USD", LocalDateTime.now());
        when(metadata.findById("AAA")).thenReturn(Optional.of(cachedMetadata));
        var service = new MarketDataService(assets, prices, metadata, "test-key", "https://provider.test", context);
        var builder = RestClient.builder().baseUrl("https://provider.test");
        var server = MockRestServiceServer.bindTo(builder).build();
        server.expect(anything()).andRespond(withStatus(HttpStatus.BAD_GATEWAY));
        ReflectionTestUtils.setField(service, "restClient", builder.build());

        assertThat(service.getHistory(1L, "USD").marketName()).isEqualTo("AAA");
        assertThat(cachedMetadata.getName()).isEqualTo("AAA");
        server.verify();
    }
}
