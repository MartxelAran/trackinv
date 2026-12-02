package com.trackinv.service;

import com.trackinv.model.AssetType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class MarketSymbolSearchServiceTest {
    private MockRestServiceServer server;
    private MarketSymbolSearchService service;

    @BeforeEach
    void setUp() {
        var builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        service = new MarketSymbolSearchService(builder, "test-secret", "https://provider.test");
    }

    @Test
    void mapsResultsWithoutMergingDifferentMarketsAndCachesRepeatedSearches() {
        server.expect(requestTo("https://provider.test/symbol_search?symbol=Apple&outputsize=20&apikey=test-secret"))
                .andRespond(withSuccess("""
                        {"status":"ok","data":[
                          {"symbol":"AAPL","instrument_name":"Apple Inc","exchange":"NASDAQ","mic_code":"XNAS","currency":"USD","instrument_type":"Common Stock","country":"United States"},
                          {"symbol":"AAPL","instrument_name":"Apple Inc","exchange":"XETR","mic_code":"XETR","currency":"EUR","instrument_type":"Common Stock","country":"Germany"}
                        ]}
                        """, MediaType.APPLICATION_JSON));

        var results = service.search(" Apple ");
        assertThat(results).hasSize(2);
        assertThat(results.getFirst().marketSymbol()).isEqualTo("AAPL:NASDAQ");
        assertThat(results.getFirst().suggestedAssetType()).isEqualTo(AssetType.STOCK);
        assertThat(results.getLast().currency()).isEqualTo("EUR");
        assertThat(service.search("apple")).isEqualTo(results);
        server.verify();
    }

    @Test
    void preservesCommodityAndCryptoPairsAndSuggestsTypes() {
        server.expect(anything()).andRespond(withSuccess("""
                {"data":[
                  {"symbol":"XAU/EUR","instrument_name":"Gold Spot / Euro","exchange":"COMMODITY","currency":"USD","instrument_type":"Precious Metal"},
                  {"symbol":"BTC/USD","exchange":"Coinbase","currency":"USD","instrument_type":"Digital Currency"},
                  {"symbol":"VWCE","exchange":"XETR","currency":"EUR","instrument_type":"ETF"},
                  {"symbol":"FUND","instrument_type":"Mutual Fund"},
                  {"instrument_name":"Missing symbol"}
                ]}
                """, MediaType.APPLICATION_JSON));

        var results = service.search("test");
        assertThat(results).hasSize(4);
        assertThat(results.get(0).marketSymbol()).isEqualTo("XAU/EUR");
        assertThat(results.get(0).currency()).isEqualTo("EUR");
        assertThat(results.get(0).suggestedAssetType()).isEqualTo(AssetType.OTHER);
        assertThat(results.get(1).marketSymbol()).isEqualTo("BTC/USD:Coinbase");
        assertThat(results.get(1).suggestedAssetType()).isEqualTo(AssetType.CRYPTO);
        assertThat(results.get(2).suggestedAssetType()).isEqualTo(AssetType.ETF);
        assertThat(results.get(3).suggestedAssetType()).isEqualTo(AssetType.FUND);
        server.verify();
    }

    @Test
    void encodesQueryAsDataRatherThanAdditionalParameters() {
        server.expect(requestTo("https://provider.test/symbol_search?symbol=S%26P%20500&outputsize=20&apikey=test-secret"))
                .andRespond(withSuccess("{\"data\":[]}", MediaType.APPLICATION_JSON));
        assertThat(service.search("S&P 500")).isEmpty();
        server.verify();
    }

    @Test
    void missingKeyReturnsHelpfulErrorWithoutCallingProvider() {
        var noKey = new MarketSymbolSearchService(RestClient.builder(), "", "https://provider.test");
        assertThatThrownBy(() -> noKey.search("Gold")).isInstanceOfSatisfying(ResponseStatusException.class,
                error -> assertThat(error.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE));
        server.verify();
    }

    @Test
    void rejectsInvalidSearchLengths() {
        for (String query : new String[]{null, "", " ", "x".repeat(101)}) {
            assertThatThrownBy(() -> service.search(query)).isInstanceOfSatisfying(ResponseStatusException.class,
                    error -> assertThat(error.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST));
        }
        server.verify();
    }

    @Test
    void handlesProviderQuotaErrorInsideHttpSuccess() {
        server.expect(anything()).andRespond(withSuccess("{\"code\":429,\"status\":\"error\",\"message\":\"quota\"}", MediaType.APPLICATION_JSON));
        assertThatThrownBy(() -> service.search("Gold")).isInstanceOfSatisfying(ResponseStatusException.class,
                error -> assertThat(error.getStatusCode()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS));
        server.verify();
    }

    @Test
    void handlesHttpQuotaError() {
        server.expect(anything()).andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));
        assertThatThrownBy(() -> service.search("Gold")).isInstanceOfSatisfying(ResponseStatusException.class,
                error -> assertThat(error.getStatusCode()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS));
        server.verify();
    }

    @Test
    void providerErrorsDoNotExposeSecretOrRequestUrl() {
        server.expect(anything()).andRespond(withStatus(HttpStatus.UNAUTHORIZED)
                .body("secret provider response test-secret"));
        assertThatThrownBy(() -> service.search("Gold")).isInstanceOfSatisfying(ResponseStatusException.class, error -> {
            assertThat(error.getStatusCode()).isEqualTo(HttpStatus.BAD_GATEWAY);
            assertThat(error.getReason()).doesNotContain("test-secret", "provider.test");
        });
        server.verify();
    }
}
