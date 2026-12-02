package com.trackinv.service;

import com.trackinv.dto.MarketSymbolResponse;
import com.trackinv.model.AssetType;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.util.UriComponentsBuilder;
import tools.jackson.databind.JsonNode;

import java.time.Instant;
import java.time.Duration;
import java.net.http.HttpClient;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.StreamSupport;

@Service
public class MarketSymbolSearchService {
    private final RestClient client;
    private final String apiKey;
    private final Map<String, CachedSearch> cache = new LinkedHashMap<>();

    @Autowired
    public MarketSymbolSearchService(
            @Value("${marketdata.twelvedata.api-key:}") String apiKey,
            @Value("${marketdata.twelvedata.base-url:https://api.twelvedata.com}") String baseUrl) {
        this(clientBuilder(), apiKey, baseUrl);
    }

    MarketSymbolSearchService(RestClient.Builder builder, String apiKey, String baseUrl) {
        this.client = builder.baseUrl(baseUrl).build();
        this.apiKey = apiKey;
    }

    private static RestClient.Builder clientBuilder() {
        var factory = new JdkClientHttpRequestFactory(HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5)).build());
        factory.setReadTimeout(Duration.ofSeconds(10));
        return RestClient.builder().requestFactory(factory);
    }

    public List<MarketSymbolResponse> search(String query) {
        String normalized = query == null ? "" : query.trim();
        if (normalized.isEmpty() || normalized.length() > 100) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Introduce entre 1 y 100 caracteres para buscar.");
        }
        String key = normalized.toUpperCase(Locale.ROOT);
        synchronized (cache) {
            CachedSearch cached = cache.get(key);
            if (cached != null && cached.expiresAt().isAfter(Instant.now())) return cached.results();
        }
        if (apiKey.isBlank()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Configura TWELVE_DATA_API_KEY en el backend para buscar símbolos. Puedes introducirlos manualmente.");
        }
        try {
            var uri = UriComponentsBuilder.fromPath("/symbol_search")
                    .queryParam("symbol", "{query}").queryParam("outputsize", 20)
                    .queryParam("apikey", "{key}").encode()
                    .buildAndExpand(Map.of("query", normalized, "key", apiKey)).toUri();
            JsonNode response = client.get().uri(uri).retrieve().body(JsonNode.class);
            if (response == null || !response.path("data").isArray()) {
                if (response != null && response.path("code").asInt() == 429) throw quotaExceeded();
                throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                        "Twelve Data no ha podido completar la búsqueda. Comprueba tu clave y el acceso de tu plan.");
            }
            List<MarketSymbolResponse> results = StreamSupport.stream(response.path("data").spliterator(), false)
                    .filter(row -> !row.path("symbol").asText("").isBlank())
                    .map(this::toResult).distinct().limit(20).toList();
            synchronized (cache) {
                if (cache.size() >= 100) cache.remove(cache.keySet().iterator().next());
                cache.put(key, new CachedSearch(results, Instant.now().plusSeconds(600)));
            }
            return results;
        } catch (ResponseStatusException exception) {
            throw exception;
        } catch (RestClientResponseException exception) {
            if (exception.getStatusCode().value() == 429) throw quotaExceeded();
            // Never propagate provider request URLs, which contain the API key.
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                    "Twelve Data no ha podido completar la búsqueda. Comprueba tu clave y el acceso de tu plan.");
        } catch (Exception exception) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                    "No se ha podido conectar con Twelve Data. Inténtalo de nuevo o introduce el símbolo manualmente.");
        }
    }

    private MarketSymbolResponse toResult(JsonNode row) {
        String symbol = row.path("symbol").asText();
        String exchange = row.path("exchange").asText("");
        String type = row.path("instrument_type").asText("");
        String normalizedExchange = exchange.toUpperCase(Locale.ROOT);
        boolean aggregate = exchange.isBlank() || normalizedExchange.contains("AGGREGATE")
                || normalizedExchange.equals("COMMODITY") || normalizedExchange.equals("FOREX");
        String marketSymbol = symbol.contains(":") || aggregate
                ? symbol : symbol + ":" + exchange;
        // The provider can report USD for XAU/EUR; the pair itself specifies its quote currency.
        String currency = symbol.contains("/") ? symbol.substring(symbol.lastIndexOf('/') + 1)
                : row.path("currency").asText("");
        if (currency.contains(":")) currency = currency.substring(0, currency.indexOf(':'));
        return new MarketSymbolResponse(symbol, row.path("instrument_name").asText(symbol), exchange,
                row.path("mic_code").asText(""), currency.toUpperCase(Locale.ROOT),
                type, row.path("country").asText(""), marketSymbol, suggestedType(type));
    }

    private AssetType suggestedType(String type) {
        return switch (type.toLowerCase(Locale.ROOT)) {
            case "etf", "exchange-traded fund" -> AssetType.ETF;
            case "mutual fund", "bond fund", "closed-end fund" -> AssetType.FUND;
            case "digital currency", "cryptocurrency" -> AssetType.CRYPTO;
            case "common stock", "preferred stock", "stock", "depositary receipt", "american depositary receipt" -> AssetType.STOCK;
            default -> AssetType.OTHER;
        };
    }

    private ResponseStatusException quotaExceeded() {
        return new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
                "Se ha alcanzado el límite de consultas de Twelve Data. Espera un poco antes de volver a buscar.");
    }

    private record CachedSearch(List<MarketSymbolResponse> results, Instant expiresAt) { }
}
