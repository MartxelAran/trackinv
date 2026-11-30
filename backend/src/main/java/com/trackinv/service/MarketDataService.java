package com.trackinv.service;

import tools.jackson.databind.JsonNode;
import com.trackinv.dto.MarketHistoryResponse;
import com.trackinv.dto.MarketPricePoint;
import com.trackinv.model.Asset;
import com.trackinv.model.MarketDailyPrice;
import com.trackinv.model.MarketSymbolMetadata;
import com.trackinv.repository.AssetRepository;
import com.trackinv.repository.MarketDailyPriceRepository;
import com.trackinv.repository.MarketSymbolMetadataRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.util.UriComponentsBuilder;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URI;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Locale;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

@Service
public class MarketDataService {

    private final AssetRepository assetRepository;
    private final MarketDailyPriceRepository marketDailyPriceRepository;
    private final MarketSymbolMetadataRepository marketSymbolMetadataRepository;
    private final RestClient restClient;
    private final String apiKey;
    private final ConcurrentMap<String, String> marketNames = new ConcurrentHashMap<>();
    private final ConcurrentMap<String, Object> symbolLocks = new ConcurrentHashMap<>();

    public MarketDataService(AssetRepository assetRepository,
                             MarketDailyPriceRepository marketDailyPriceRepository,
                             MarketSymbolMetadataRepository marketSymbolMetadataRepository,
                             @Value("${marketdata.twelvedata.api-key:}") String apiKey,
                             @Value("${marketdata.twelvedata.base-url:https://api.twelvedata.com}") String baseUrl) {
        this.assetRepository = assetRepository;
        this.marketDailyPriceRepository = marketDailyPriceRepository;
        this.marketSymbolMetadataRepository = marketSymbolMetadataRepository;
        this.restClient = RestClient.create(baseUrl);
        this.apiKey = apiKey;
    }

    public MarketHistoryResponse getHistory(Long assetId, String requestedCurrency) {
        return getHistory(assetId, requestedCurrency, true);
    }

    public MarketHistoryResponse getHistoryForValuation(Long assetId, String requestedCurrency) {
        return getHistory(assetId, requestedCurrency, false);
    }

    private MarketHistoryResponse getHistory(Long assetId, String requestedCurrency, boolean resolveProductName) {
        Asset asset = assetRepository.findById(assetId).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Asset not found"));
        if (asset.getMarketSymbol() == null || asset.getMarketSymbol().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Choose a market reference symbol for this asset first");
        }
        String targetCurrency = requestedCurrency.trim().toUpperCase();
        if (!targetCurrency.equals("EUR") && !targetCurrency.equals("USD")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Chart currency must be EUR or USD");
        }

        try {
            PriceSeries sourceSeries = fetchSeries(asset.getMarketSymbol(), asset.getCurrency());
            String marketName = resolveProductName
                    ? resolveMarketName(asset.getMarketSymbol(), sourceSeries, asset.getName())
                    : asset.getName();
            if (sourceSeries.currency().equals(targetCurrency)) {
                return toResponse(asset.getMarketSymbol(), marketName, sourceSeries, targetCurrency, sourceSeries.prices());
            }

            if (!isSupportedConversion(sourceSeries.currency(), targetCurrency)) {
                throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                        "Historical conversion is only available between EUR and USD");
            }
            PriceSeries eurUsd = fetchSeries("EUR/USD", "USD");
            NavigableMap<LocalDate, BigDecimal> rates = new TreeMap<>();
            eurUsd.prices().forEach(point -> rates.put(point.date(), point.close()));

            List<MarketPricePoint> convertedPrices = sourceSeries.prices().stream()
                    .map(point -> convert(point, rates, sourceSeries.currency()))
                    .filter(java.util.Objects::nonNull)
                    .toList();
            return toResponse(asset.getMarketSymbol(), marketName, sourceSeries, targetCurrency, convertedPrices);
        } catch (ResponseStatusException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                    "Could not retrieve market history for the selected symbol");
        }
    }

    private PriceSeries fetchSeries(String symbol, String fallbackCurrency) {
        String normalizedSymbol = symbol.trim().toUpperCase(Locale.ROOT);
        Object lock = symbolLocks.computeIfAbsent(normalizedSymbol, ignored -> new Object());
        synchronized (lock) {
            List<MarketDailyPrice> cached = marketDailyPriceRepository.findBySymbolOrderByPriceDateAsc(normalizedSymbol);
            LocalDateTime now = LocalDateTime.now();
            LocalDateTime latestFetch = cached.stream().map(MarketDailyPrice::getFetchedAt)
                    .filter(java.util.Objects::nonNull).max(Comparator.naturalOrder()).orElse(null);
            boolean fetchedToday = latestFetch != null && latestFetch.toLocalDate().equals(now.toLocalDate());
            MarketSymbolMetadata metadata = marketSymbolMetadataRepository.findById(normalizedSymbol).orElse(null);
            boolean attemptedToday = metadata != null && metadata.getLastAttemptAt() != null
                    && metadata.getLastAttemptAt().toLocalDate().equals(now.toLocalDate());
            if (!cached.isEmpty() && (fetchedToday || attemptedToday)) {
                return fromCache(normalizedSymbol, fallbackCurrency, cached);
            }
            boolean attemptedRecently = metadata != null && metadata.getLastAttemptAt() != null
                    && metadata.getLastAttemptAt().isAfter(now.minusMinutes(1));
            if (cached.isEmpty() && attemptedRecently) {
                throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                        "Market data provider was queried for " + normalizedSymbol + " less than a minute ago");
            }

            if (apiKey.isBlank()) {
                if (!cached.isEmpty()) return fromCache(normalizedSymbol, fallbackCurrency, cached);
                throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                        "Set TWELVE_DATA_API_KEY in the backend environment to load market history");
            }

            int outputSize = cached.isEmpty()
                    || cached.get(cached.size() - 1).getPriceDate().isBefore(LocalDate.now().minusDays(45))
                    ? 5000 : 30;
            try {
                markAttempt(normalizedSymbol, fallbackCurrency);
                PriceSeries downloaded = downloadSeries(normalizedSymbol, fallbackCurrency, outputSize);
                saveSeries(normalizedSymbol, downloaded);
                saveMetadata(normalizedSymbol, downloaded);
                return fromCache(normalizedSymbol, fallbackCurrency,
                        marketDailyPriceRepository.findBySymbolOrderByPriceDateAsc(normalizedSymbol));
            } catch (RuntimeException exception) {
                if (!cached.isEmpty()) return fromCache(normalizedSymbol, fallbackCurrency, cached);
                throw exception;
            }
        }
    }

    private PriceSeries downloadSeries(String symbol, String fallbackCurrency, int outputSize) {
        URI uri = UriComponentsBuilder.fromPath("/time_series")
                .queryParam("symbol", symbol)
                .queryParam("interval", "1day")
                .queryParam("outputsize", outputSize)
                .queryParam("apikey", apiKey)
                .build().encode().toUri();
        JsonNode response = restClient.get().uri(uri).retrieve().body(JsonNode.class);
        if (response == null || !response.path("values").isArray()) {
            String message = response == null ? "Empty response from market data provider"
                    : response.path("message").asText("Symbol not found or unavailable on your plan");
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, message);
        }
        List<MarketPricePoint> prices = java.util.stream.StreamSupport
                .stream(response.path("values").spliterator(), false)
                .filter(row -> row.hasNonNull("datetime") && row.hasNonNull("close"))
                .map(row -> new MarketPricePoint(LocalDate.parse(row.path("datetime").asText()),
                        new BigDecimal(row.path("close").asText())))
                .sorted(Comparator.comparing(MarketPricePoint::date))
                .toList();
        String currency = response.path("meta").path("currency").asText("");
        if (currency.isBlank()) {
            currency = symbol.contains("/") ? symbol.substring(symbol.lastIndexOf('/') + 1) : fallbackCurrency;
        }
        String name = response.path("meta").path("name").asText(symbol);
        String exchange = response.path("meta").path("exchange").asText("");
        return new PriceSeries(name, exchange, currency.toUpperCase(), prices);
    }

    private PriceSeries fromCache(String symbol, String fallbackCurrency, List<MarketDailyPrice> cached) {
        if (cached.isEmpty()) throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                "No cached market prices are available for " + symbol);
        MarketSymbolMetadata metadata = marketSymbolMetadataRepository.findById(symbol).orElse(null);
        String currency = cached.get(0).getCurrency();
        if (currency == null || currency.isBlank()) currency = fallbackCurrency;
        String name = metadata == null || metadata.getName() == null ? symbol : metadata.getName();
        String exchange = metadata == null || metadata.getExchange() == null ? "" : metadata.getExchange();
        List<MarketPricePoint> prices = cached.stream()
                .map(row -> new MarketPricePoint(row.getPriceDate(), row.getClose())).toList();
        return new PriceSeries(name, exchange, currency.toUpperCase(Locale.ROOT), prices);
    }

    private void saveSeries(String symbol, PriceSeries series) {
        LocalDateTime fetchedAt = LocalDateTime.now();
        Map<LocalDate, MarketDailyPrice> existingByDate = new HashMap<>();
        marketDailyPriceRepository.findBySymbolOrderByPriceDateAsc(symbol)
                .forEach(row -> existingByDate.put(row.getPriceDate(), row));
        List<MarketDailyPrice> changedRows = series.prices().stream().map(point -> {
            MarketDailyPrice existing = existingByDate.get(point.date());
            if (existing == null) {
                return new MarketDailyPrice(symbol, point.date(), series.currency(), point.close(), fetchedAt);
            }
            existing.update(point.close(), fetchedAt);
            return existing;
        }).toList();
        marketDailyPriceRepository.saveAll(changedRows);
    }

    private void saveMetadata(String symbol, PriceSeries series) {
        MarketSymbolMetadata metadata = marketSymbolMetadataRepository.findById(symbol)
                .orElseGet(() -> new MarketSymbolMetadata(symbol, series.name(), series.exchange(),
                        series.currency(), LocalDateTime.now()));
        metadata.update(series.name(), series.exchange(), series.currency(), LocalDateTime.now());
        marketSymbolMetadataRepository.save(metadata);
    }

    private void markAttempt(String symbol, String fallbackCurrency) {
        MarketSymbolMetadata metadata = marketSymbolMetadataRepository.findById(symbol)
                .orElseGet(() -> new MarketSymbolMetadata(symbol, symbol, "", fallbackCurrency, LocalDateTime.now()));
        metadata.markAttempt(LocalDateTime.now());
        marketSymbolMetadataRepository.save(metadata);
    }

    private MarketHistoryResponse toResponse(String symbol, String marketName, PriceSeries sourceSeries,
                                             String targetCurrency, List<MarketPricePoint> prices) {
        if (prices.isEmpty()) {
            return new MarketHistoryResponse(symbol, marketName, sourceSeries.exchange(),
                    sourceSeries.currency(), targetCurrency, prices, null, null, null, null);
        }
        MarketPricePoint latest = prices.get(prices.size() - 1);
        BigDecimal dailyChange = null;
        BigDecimal dailyChangePercent = null;
        if (prices.size() > 1) {
            BigDecimal previousClose = prices.get(prices.size() - 2).close();
            dailyChange = latest.close().subtract(previousClose);
            if (previousClose.signum() != 0) {
                dailyChangePercent = dailyChange.divide(previousClose, 8, RoundingMode.HALF_UP)
                        .multiply(BigDecimal.valueOf(100)).setScale(2, RoundingMode.HALF_UP);
            }
        }
        return new MarketHistoryResponse(symbol, marketName, sourceSeries.exchange(),
                sourceSeries.currency(), targetCurrency, prices, latest.date(), latest.close(),
                dailyChange, dailyChangePercent);
    }

    private String resolveMarketName(String symbol, PriceSeries series, String fallbackName) {
        if (!series.name().isBlank() && !series.name().equalsIgnoreCase(symbol)) return series.name();
        String cacheKey = symbol.toUpperCase(Locale.ROOT) + "|" + series.exchange().toUpperCase(Locale.ROOT);
        return marketNames.computeIfAbsent(cacheKey, ignored -> {
            String name = searchMarketName(symbol, series.exchange(), fallbackName);
            MarketSymbolMetadata metadata = marketSymbolMetadataRepository.findById(symbol.toUpperCase(Locale.ROOT))
                    .orElseGet(() -> new MarketSymbolMetadata(symbol.toUpperCase(Locale.ROOT), name,
                            series.exchange(), series.currency(), LocalDateTime.now()));
            metadata.update(name, series.exchange(), series.currency(), LocalDateTime.now());
            marketSymbolMetadataRepository.save(metadata);
            return name;
        });
    }

    private String searchMarketName(String symbol, String exchange, String fallbackName) {
        try {
            var uriBuilder = UriComponentsBuilder.fromPath("/symbol_search")
                    .queryParam("symbol", symbol)
                    .queryParam("apikey", apiKey);
            if (!exchange.isBlank()) uriBuilder.queryParam("exchange", exchange);
            JsonNode response = restClient.get().uri(uriBuilder.build().encode().toUri())
                    .retrieve().body(JsonNode.class);
            JsonNode results = response == null ? null : response.path("data");
            if (results != null && results.isArray()) {
                for (JsonNode result : results) {
                    if (result.path("symbol").asText().equalsIgnoreCase(symbol)) {
                        String name = result.path("instrument_name").asText(
                                result.path("name").asText(""));
                        if (!name.isBlank()) return name;
                    }
                }
            }
        } catch (Exception ignored) {
            // Market history remains usable when the provider's reference lookup is unavailable.
        }
        return fallbackName == null || fallbackName.isBlank() ? symbol : fallbackName;
    }

    private boolean isSupportedConversion(String from, String to) {
        return (from.equals("EUR") && to.equals("USD")) || (from.equals("USD") && to.equals("EUR"));
    }

    private MarketPricePoint convert(MarketPricePoint point,
                                     NavigableMap<LocalDate, BigDecimal> eurUsdRates,
                                     String sourceCurrency) {
        var rateEntry = eurUsdRates.floorEntry(point.date());
        if (rateEntry == null || rateEntry.getValue().signum() <= 0) return null;
        BigDecimal converted = sourceCurrency.equals("EUR")
                ? point.close().multiply(rateEntry.getValue())
                : point.close().divide(rateEntry.getValue(), 10, RoundingMode.HALF_UP);
        return new MarketPricePoint(point.date(), converted);
    }

    private record PriceSeries(String name, String exchange, String currency, List<MarketPricePoint> prices) { }
}
