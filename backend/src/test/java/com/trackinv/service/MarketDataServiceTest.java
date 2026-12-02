package com.trackinv.service;

import com.trackinv.model.Asset;
import com.trackinv.model.MarketDailyPrice;
import com.trackinv.repository.AssetRepository;
import com.trackinv.repository.MarketDailyPriceRepository;
import com.trackinv.repository.MarketSymbolMetadataRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Map;
import java.util.LinkedHashMap;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import com.trackinv.model.MarketSymbolMetadata;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

@ExtendWith(MockitoExtension.class)
class MarketDataServiceTest {
    @Mock AssetRepository assets;
    @Mock MarketDailyPriceRepository prices;
    @Mock MarketSymbolMetadataRepository metadata;
    @Mock PortfolioContext context;
    private MarketDataService service;
    private MockRestServiceServer server;
    private Asset asset;

    @BeforeEach void setUp() {
        when(context.id()).thenReturn(10L);
        asset = new Asset(); asset.setName("Owned emerging markets fund"); asset.setMarketSymbol("EEM"); asset.setCurrency("EUR");
        when(assets.findByIdAndPortfolioId(1L, 10L)).thenReturn(Optional.of(asset));
        service = new MarketDataService(assets, prices, metadata, "test-secret", "https://provider.test", context);
        var builder = RestClient.builder().baseUrl("https://provider.test");
        server = MockRestServiceServer.bindTo(builder).build();
        ReflectionTestUtils.setField(service, "restClient", builder.build());
    }

    @ParameterizedTest @ValueSource(ints = {401, 403, 404, 429})
    void reportsProviderHttpErrorsWithoutRevealingApiKeyOrLoggingOutUser(int status) {
        asset.setMarketSymbol("IE000QAZP7L2");
        server.expect(anything()).andRespond(withStatus(HttpStatus.valueOf(status)).body("private provider message test-secret"));

        assertThatThrownBy(() -> service.getHistory(1L, "USD")).isInstanceOfSatisfying(ResponseStatusException.class, error -> {
            assertThat(error.getReason()).doesNotContain("test-secret", "provider.test", "private provider message");
            assertThat(error.getStatusCode().value()).isNotEqualTo(401);
            if (status == 404) assertThat(error.getReason()).contains("IE000QAZP7L2", "ISIN", "ticker");
            if (status == 403) assertThat(error.getReason()).contains("plan");
            if (status == 401) assertThat(error.getReason()).contains("clave API");
            if (status == 429) assertThat(error.getStatusCode().value()).isEqualTo(429);
        });
        server.verify();
    }

    @Test void handlesProviderErrorsReturnedInsideHttp200() {
        server.expect(anything()).andRespond(withSuccess("{\"status\":\"error\",\"code\":404,\"message\":\"secret test-secret\"}", MediaType.APPLICATION_JSON));
        assertThatThrownBy(() -> service.getHistory(1L, "USD")).isInstanceOfSatisfying(ResponseStatusException.class,
                error -> assertThat(error.getReason()).contains("no reconoce", "EEM").doesNotContain("test-secret"));
        server.verify();
    }

    @ParameterizedTest @ValueSource(ints = {200, 404})
    void distinguishesPlanRestrictedFundFromUnknownSymbol(int status) {
        asset.setMarketSymbol("0P0001CJGW:OTC");
        String body = "{\"code\":404,\"message\":\"This symbol is available starting with the Grow or Venture plan. Consider upgrading now test-secret\"}";
        server.expect(anything()).andRespond(withStatus(HttpStatus.valueOf(status)).contentType(MediaType.APPLICATION_JSON).body(body));
        assertThatThrownBy(() -> service.getHistory(1L, "USD")).isInstanceOfSatisfying(ResponseStatusException.class,
                error -> assertThat(error.getReason()).contains("reconoce", "0P0001CJGW:OTC", "plan")
                        .doesNotContain("no reconoce", "ISIN", "test-secret"));
        verify(prices, never()).saveAll(any());
        server.verify();
    }

    @Test void reportsConnectionFailure() {
        server.expect(anything()).andRespond(withException(new IOException("request URL contains apikey=test-secret")));
        assertThatThrownBy(() -> service.getHistory(1L, "USD")).isInstanceOfSatisfying(ResponseStatusException.class,
                error -> assertThat(error.getReason()).contains("conectar con Twelve Data").doesNotContain("test-secret"));
        server.verify();
    }

    @Test void storesOnlySanitizedProviderFailureForQuoteHealth() {
        var stored = new MarketSymbolMetadata("EEM", "Public", "NYSE", "USD", LocalDateTime.now());
        when(metadata.findById("EEM")).thenReturn(Optional.of(stored));
        server.expect(anything()).andRespond(withStatus(HttpStatus.NOT_FOUND).body(
                "{\"message\":\"This symbol is available starting with the Grow plan test-secret\"}"));
        assertThatThrownBy(() -> service.getHistory(1L, "USD")).isInstanceOf(ResponseStatusException.class);
        assertThat(stored.getLastError()).contains("plan").doesNotContain("test-secret", "provider.test"); server.verify();
    }

    @Test void emptyHistoryHasSpecificError() {
        server.expect(anything()).andRespond(withSuccess("{\"status\":\"ok\",\"values\":[]}", MediaType.APPLICATION_JSON));
        assertThatThrownBy(() -> service.getHistory(1L, "USD")).isInstanceOfSatisfying(ResponseStatusException.class,
                error -> assertThat(error.getReason()).contains("no ha devuelto cotizaciones"));
        server.verify();
    }

    @Test void preservesCachedPricesIfProviderFails() {
        when(prices.findBySymbolOrderByPriceDateAsc("EEM")).thenReturn(List.of(new MarketDailyPrice(
                "EEM", LocalDate.now().minusDays(2), "USD", new BigDecimal("52.10"), LocalDateTime.now().minusDays(1))));
        server.expect(anything()).andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));
        assertThat(service.getHistoryForValuation(1L, "USD").latestClose()).isEqualByComparingTo("52.10");
        verify(prices, never()).saveAll(any());
        server.verify();
    }

    @Test void distinguishesDatabaseFailureFromProviderFailure() {
        when(prices.findBySymbolOrderByPriceDateAsc("EEM")).thenThrow(new DataAccessResourceFailureException("database unavailable"));
        assertThatThrownBy(() -> service.getHistory(1L, "USD")).isInstanceOfSatisfying(ResponseStatusException.class,
                error -> assertThat(error.getReason()).contains("base de datos"));
        server.verify();
    }

    @Test void downloadsAndCachesQualifiedEtfSymbol() {
        asset.setMarketSymbol("EEM:NYSE");
        List<MarketDailyPrice> cached = new ArrayList<>();
        when(prices.findBySymbolOrderByPriceDateAsc("EEM:NYSE")).thenAnswer(invocation -> List.copyOf(cached));
        when(prices.saveAll(any())).thenAnswer(invocation -> {
            Iterable<MarketDailyPrice> rows = invocation.getArgument(0); rows.forEach(cached::add); return cached;
        });
        server.expect(requestTo("https://provider.test/time_series?symbol=EEM%3ANYSE&interval=1day&outputsize=5000&apikey=test-secret"))
                .andRespond(withSuccess("""
                        {"status":"ok","meta":{"currency":"USD","exchange":"NYSE"},
                         "values":[{"datetime":"2026-12-01","close":"52.10"}]}
                        """, MediaType.APPLICATION_JSON));

        assertThat(service.getHistoryForValuation(1L, "USD").latestClose()).isEqualByComparingTo("52.10");
        assertThat(cached).hasSize(1);
        var checked = service.checkReference(" eem:nyse ", "EUR");
        assertThat(checked.marketSymbol()).isEqualTo("EEM:NYSE");
        assertThat(checked.currency()).isEqualTo("USD");
        assertThat(checked.latestDate()).hasToString("2026-12-01");
        verify(prices, times(1)).saveAll(any());
        server.verify();
    }

    @Test void identicalRepeatedDatesAreSavedOnceIncludingDifferentDecimalScales() {
        rememberCache();
        server.expect(anything()).andRespond(withSuccess("""
                {"meta":{"currency":"USD"},"values":[
                  {"datetime":"2013-03-11","close":"39.95000"},
                  {"datetime":"2013-03-11","close":"39.95"},
                  {"datetime":"2026-12-01","close":"52.10"}]}
                """, MediaType.APPLICATION_JSON));
        var result = service.getHistoryForValuation(1L, "USD");
        assertThat(result.prices()).hasSize(2);
        assertThat(result.warnings()).isEmpty();
        assertThat(service.getHistoryForValuation(1L, "USD").prices()).hasSize(2);
        verify(prices, times(1)).saveAll(any());
        server.verify();
    }

    @Test void conflictingPricesAreExcludedAndTheirWarningSurvivesCacheReads() {
        rememberCache();
        server.expect(anything()).andRespond(withSuccess("""
                {"meta":{"currency":"USD"},"values":[
                  {"datetime":"2017-03-20","close":"39.98500"},
                  {"datetime":"2017-03-20","close":"39.95000"},
                  {"datetime":"2017-03-20","close":"39.98500"},
                  {"datetime":"2026-12-01","close":"52.10"}]}
                """, MediaType.APPLICATION_JSON));
        var result = service.getHistoryForValuation(1L, "USD");
        assertThat(result.prices()).hasSize(1);
        assertThat(result.prices().getFirst().date()).hasToString("2026-12-01");
        assertThat(result.warnings()).singleElement().asString().contains("1 fecha");
        assertThat(service.getHistoryForValuation(1L, "USD").warnings()).isEqualTo(result.warnings());
        server.verify();
    }

    @Test void allConflictingPricesCannotCreateAnInventedQuote() {
        server.expect(anything()).andRespond(withSuccess("""
                {"values":[{"datetime":"2017-03-20","close":"39.985"},
                           {"datetime":"2017-03-20","close":"39.95"}]}
                """, MediaType.APPLICATION_JSON));
        assertThatThrownBy(() -> service.getHistoryForValuation(1L, "USD"))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        error -> assertThat(error.getReason()).contains("cotizaciones consistentes"));
        verify(prices, never()).saveAll(any());
        server.verify();
    }

    @Test void simultaneousChartAndValuationRequestsFetchAndWriteOnce() throws Exception {
        rememberCache();
        server.expect(anything()).andRespond(withSuccess("""
                {"meta":{"currency":"USD"},"values":[{"datetime":"2026-12-01","close":"52.10"},
                                                         {"datetime":"2026-12-01","close":"52.100"}]}
                """, MediaType.APPLICATION_JSON));
        var first = CompletableFuture.supplyAsync(() -> service.getHistoryForValuation(1L, "USD"));
        var second = CompletableFuture.supplyAsync(() -> service.getHistoryForValuation(1L, "USD"));
        assertThat(first.get(10, TimeUnit.SECONDS).prices()).hasSize(1);
        assertThat(second.get(10, TimeUnit.SECONDS).prices()).hasSize(1);
        verify(prices, times(1)).saveAll(any());
        server.verify();
    }

    private void rememberCache() {
        Map<String, MarketDailyPrice> stored = new LinkedHashMap<>();
        Map<String, MarketSymbolMetadata> symbols = new LinkedHashMap<>();
        when(prices.findBySymbolOrderByPriceDateAsc("EEM")).thenAnswer(invocation -> List.copyOf(stored.values()));
        when(prices.saveAll(any())).thenAnswer(invocation -> {
            Iterable<MarketDailyPrice> rows = invocation.getArgument(0);
            for (MarketDailyPrice row : rows) {
                String key = row.getPriceDate() + "|" + row.getCurrency();
                assertThat(stored.put(key, row)).as("Each fetched date is written only once").isNull();
            }
            return List.copyOf(stored.values());
        });
        when(metadata.findById("EEM")).thenAnswer(invocation -> Optional.ofNullable(symbols.get("EEM")));
        when(metadata.save(any())).thenAnswer(invocation -> {
            MarketSymbolMetadata row = invocation.getArgument(0); symbols.put(row.getSymbol(), row); return row;
        });
    }
}
