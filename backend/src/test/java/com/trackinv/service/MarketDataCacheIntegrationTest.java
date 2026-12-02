package com.trackinv.service;

import com.trackinv.model.Asset;
import com.trackinv.model.MarketDailyPrice;
import com.trackinv.repository.AssetRepository;
import com.trackinv.repository.MarketDailyPriceRepository;
import com.trackinv.repository.MarketSymbolMetadataRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.anything;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

@SpringBootTest
@Transactional
class MarketDataCacheIntegrationTest {
    @Autowired MarketDailyPriceRepository prices;
    @Autowired MarketSymbolMetadataRepository metadata;
    private MarketDataService service;
    private MockRestServiceServer server;
    private String symbol;

    @BeforeEach void setUp() {
        symbol = ("CACHE_TEST_" + UUID.randomUUID()).toUpperCase(java.util.Locale.ROOT);
        var assets = mock(AssetRepository.class);
        var context = mock(PortfolioContext.class);
        when(context.id()).thenReturn(10L);
        Asset asset = new Asset(); asset.setName("Cache regression fixture"); asset.setMarketSymbol(symbol); asset.setCurrency("USD");
        when(assets.findByIdAndPortfolioId(1L, 10L)).thenReturn(Optional.of(asset));
        service = new MarketDataService(assets, prices, metadata, "test-key", "https://provider.test", context);
        var builder = RestClient.builder().baseUrl("https://provider.test");
        server = MockRestServiceServer.bindTo(builder).build();
        ReflectionTestUtils.setField(service, "restClient", builder.build());
    }

    @Test void repeatedProviderDatesDoNotViolatePostgresUniqueConstraint() {
        respond("""
                {"datetime":"2013-03-11","close":"39.95"},
                {"datetime":"2013-03-11","close":"39.95000"},
                {"datetime":"2026-12-01","close":"52.10"}
                """);
        assertThat(service.getHistoryForValuation(1L, "USD").prices()).hasSize(2);
        prices.flush();
        assertThat(prices.findBySymbolOrderByPriceDateAsc(symbol)).hasSize(2);
        assertThat(service.getHistoryForValuation(1L, "USD").prices()).hasSize(2);
        server.verify();
    }

    @Test void consistentCorrectionUpdatesExistingRowRatherThanInsertingAgain() {
        var old = prices.saveAndFlush(new MarketDailyPrice(symbol, LocalDate.of(2013, 3, 11), "USD",
                new BigDecimal("39.90"), LocalDateTime.now().minusDays(1)));
        Long originalId = old.getId();
        respond("""
                {"datetime":"2013-03-11","close":"39.95"},
                {"datetime":"2013-03-11","close":"39.950"}
                """);
        service.getHistoryForValuation(1L, "USD"); prices.flush();
        var updated = prices.findBySymbolOrderByPriceDateAsc(symbol);
        assertThat(updated).hasSize(1);
        assertThat(updated.getFirst().getId()).isEqualTo(originalId);
        assertThat(updated.getFirst().getClose()).isEqualByComparingTo("39.95");
        server.verify();
    }

    @Test void ambiguousNewValuesPreservePreviouslyStoredQuoteAndPersistWarning() {
        prices.saveAndFlush(new MarketDailyPrice(symbol, LocalDate.of(2017, 3, 20), "USD",
                new BigDecimal("39.80"), LocalDateTime.now().minusDays(1)));
        respond("""
                {"datetime":"2017-03-20","close":"39.985"},
                {"datetime":"2017-03-20","close":"39.95"},
                {"datetime":"2026-12-01","close":"52.10"}
                """);
        var result = service.getHistoryForValuation(1L, "USD"); prices.flush();
        assertThat(result.warnings()).hasSize(1);
        assertThat(prices.findBySymbolOrderByPriceDateAsc(symbol).getFirst().getClose()).isEqualByComparingTo("39.80");
        assertThat(metadata.findById(symbol).orElseThrow().getHistoryWarning()).isNotBlank();
        server.verify();
    }

    private void respond(String rows) {
        server.expect(anything()).andRespond(withSuccess("{\"meta\":{\"currency\":\"USD\"},\"values\":[" + rows + "]}", MediaType.APPLICATION_JSON));
    }
}
