package com.trackinv.service;

import tools.jackson.databind.JsonNode;
import com.trackinv.dto.MarketHistoryResponse;
import com.trackinv.dto.MarketPricePoint;
import com.trackinv.dto.MarketReferenceResponse;
import com.trackinv.model.Asset;
import com.trackinv.model.MarketDailyPrice;
import com.trackinv.model.MarketSymbolMetadata;
import com.trackinv.repository.AssetRepository;
import com.trackinv.repository.MarketDailyPriceRepository;
import com.trackinv.repository.MarketSymbolMetadataRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.util.UriComponentsBuilder;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URI;
import java.net.http.HttpClient;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Locale;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.HashSet;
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
    private final PortfolioContext portfolioContext;
    private final ConcurrentMap<String, String> marketNames = new ConcurrentHashMap<>();
    private final ConcurrentMap<String, Object> symbolLocks = new ConcurrentHashMap<>();

    public MarketDataService(AssetRepository assetRepository,
                             MarketDailyPriceRepository marketDailyPriceRepository,
                             MarketSymbolMetadataRepository marketSymbolMetadataRepository,
                             @Value("${marketdata.twelvedata.api-key:}") String apiKey,
                             @Value("${marketdata.twelvedata.base-url:https://api.twelvedata.com}") String baseUrl,
                             PortfolioContext portfolioContext) {
        this.assetRepository = assetRepository;
        this.marketDailyPriceRepository = marketDailyPriceRepository;
        this.marketSymbolMetadataRepository = marketSymbolMetadataRepository;
        var factory = new JdkClientHttpRequestFactory(HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build());
        factory.setReadTimeout(Duration.ofSeconds(15));
        this.restClient = RestClient.builder().baseUrl(baseUrl).requestFactory(factory).build();
        this.apiKey = apiKey;
        this.portfolioContext = portfolioContext;
    }

    public MarketHistoryResponse getHistory(Long assetId, String requestedCurrency) {
        return getHistory(assetId, requestedCurrency, true);
    }

    public MarketHistoryResponse getHistoryForValuation(Long assetId, String requestedCurrency) {
        return getHistory(assetId, requestedCurrency, false);
    }

    public MarketHistoryResponse getWatchlistHistory(String symbol, String currency, String name) {
        try {
            PriceSeries series = fetchSeries(symbol, currency);
            return toResponse(symbol, name, series, series.currency(), series.prices());
        } catch (ResponseStatusException exception) { throw exception; }
        catch (Exception exception) { throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "No se ha podido consultar el histórico de este producto. Inténtalo de nuevo."); }
    }

    public void checkAssetReference(Long assetId) {
        Asset asset = assetRepository.findByIdAndPortfolioId(assetId, portfolioContext.id()).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Activo no encontrado."));
        checkReference(asset.getMarketSymbol(), asset.getCurrency());
    }

    // Shared cache writes must commit under the symbol lock, independently of the asset transaction.
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public MarketReferenceResponse checkReference(String symbol, String currency) {
        if (symbol == null || symbol.isBlank() || symbol.trim().length() > 100
                || currency == null || !currency.matches("[A-Z]{3}")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Introduce un símbolo de hasta 100 caracteres y una divisa de tres letras.");
        }
        String normalized = symbol.trim().toUpperCase(Locale.ROOT);
        PriceSeries series = fetchSeries(normalized, currency);
        if (series.prices().isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "No hay cotizaciones disponibles para «" + normalized + "».");
        }
        return new MarketReferenceResponse(normalized, series.currency(),
                series.prices().getLast().date(), warnings(series));
    }

    private MarketHistoryResponse getHistory(Long assetId, String requestedCurrency, boolean resolveProductName) {
        Asset asset = assetRepository.findByIdAndPortfolioId(assetId, portfolioContext.id()).orElseThrow(() ->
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
                    ? resolveMarketName(asset.getMarketSymbol(), sourceSeries)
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
            return toResponse(asset.getMarketSymbol(), marketName, sourceSeries, targetCurrency, convertedPrices,
                    warnings(sourceSeries, eurUsd));
        } catch (ResponseStatusException exception) {
            throw exception;
        } catch (DataIntegrityViolationException exception) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Se ha producido un conflicto al actualizar la caché de cotizaciones. Vuelve a consultar el histórico.");
        } catch (DataAccessException exception) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "No se ha podido consultar o actualizar la caché de cotizaciones en la base de datos. Revisa el registro del backend para conocer la causa.");
        } catch (Exception exception) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                    "No se ha podido procesar el histórico del símbolo seleccionado. Inténtalo de nuevo.");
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
                        "Ya se intentó consultar «" + normalizedSymbol + "» hace menos de un minuto. Espera un minuto antes de reintentar o guarda otro símbolo.");
            }

            if (apiKey.isBlank()) {
                if (!cached.isEmpty()) return fromCache(normalizedSymbol, fallbackCurrency, cached);
                throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                        "Configura TWELVE_DATA_API_KEY en el backend y reinícialo para consultar históricos.");
            }

            int outputSize = cached.isEmpty()
                    || cached.get(cached.size() - 1).getPriceDate().isBefore(LocalDate.now().minusDays(45))
                    ? 5000 : 30;
            try {
                markAttempt(normalizedSymbol, fallbackCurrency);
                PriceSeries downloaded = downloadSeries(normalizedSymbol, fallbackCurrency, outputSize);
                saveSeries(normalizedSymbol, downloaded);
                saveMetadata(normalizedSymbol, downloaded, outputSize == 5000);
                return fromCache(normalizedSymbol, fallbackCurrency,
                        marketDailyPriceRepository.findBySymbolOrderByPriceDateAsc(normalizedSymbol));
            } catch (RuntimeException exception) {
                recordFailure(normalizedSymbol, exception);
                if (!cached.isEmpty()) return fromCache(normalizedSymbol, fallbackCurrency, cached);
                throw exception;
            }
        }
    }

    private PriceSeries downloadSeries(String symbol, String fallbackCurrency, int outputSize) {
        URI uri = UriComponentsBuilder.fromPath("/time_series")
                .queryParam("symbol", "{symbol}")
                .queryParam("interval", "1day")
                .queryParam("outputsize", outputSize)
                .queryParam("apikey", "{key}")
                .encode().buildAndExpand(Map.of("symbol", symbol, "key", apiKey)).toUri();
        JsonNode response;
        try {
            response = restClient.get().uri(uri).retrieve().body(JsonNode.class);
        } catch (RestClientResponseException exception) {
            // Provider exceptions include request URLs containing the API key. Never expose their message/cause.
            throw providerFailure(symbol, exception.getStatusCode().value(), exception.getResponseBodyAsString());
        } catch (ResourceAccessException exception) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "El backend no ha podido conectar con Twelve Data o la consulta ha agotado el tiempo de espera. Revisa la conexión y vuelve a intentarlo.");
        }
        if (response == null || !response.path("values").isArray()) {
            throw providerFailure(symbol, response == null ? 0 : response.path("code").asInt(0),
                    response == null ? "" : response.path("message").asText(""));
        }
        NavigableMap<LocalDate, BigDecimal> unique = new TreeMap<>();
        Set<LocalDate> conflictingDates = new HashSet<>();
        for (JsonNode row : response.path("values")) {
            if (!row.hasNonNull("datetime") || !row.hasNonNull("close")) continue;
            LocalDate date = LocalDate.parse(row.path("datetime").asText());
            BigDecimal close = new BigDecimal(row.path("close").asText());
            BigDecimal previous = unique.putIfAbsent(date, close);
            if (previous != null && previous.compareTo(close) != 0) conflictingDates.add(date);
        }
        // Never select an arbitrary price when the provider contradicts itself on the same date.
        conflictingDates.forEach(unique::remove);
        List<MarketPricePoint> prices = unique.entrySet().stream()
                .map(entry -> new MarketPricePoint(entry.getKey(), entry.getValue())).toList();
        if (prices.isEmpty()) throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                "Twelve Data no ha devuelto cotizaciones consistentes para «" + symbol + "». Comprueba la referencia o prueba otro mercado.");
        String currency = response.path("meta").path("currency").asText("");
        if (currency.isBlank()) {
            currency = symbol.contains("/") ? symbol.substring(symbol.lastIndexOf('/') + 1).split(":")[0] : fallbackCurrency;
        }
        String name = response.path("meta").path("name").asText(symbol);
        String exchange = response.path("meta").path("exchange").asText("");
        String warning = conflictingDates.isEmpty() ? null : "En una descarga de «" + symbol + "», Twelve Data devolvió precios distintos para "
                + conflictingDates.size() + (conflictingDates.size() == 1 ? " fecha" : " fechas")
                + ". Los registros contradictorios se excluyeron de la actualización; se conservan las cotizaciones válidas anteriores, si existían.";
        return new PriceSeries(name, exchange, currency.toUpperCase(Locale.ROOT), prices, warning);
    }

    private ResponseStatusException providerFailure(String symbol, int code, String message) {
        // Twelve Data also uses 404 for instruments restricted to a paid plan.
        // Inspect only to classify; never forward provider text containing credentials or URLs.
        String detail = message.toLowerCase(Locale.ROOT);
        if ((code == 404 || code == 403) && detail.contains("plan")
                && (detail.contains("starting with") || detail.contains("upgrad") || detail.contains("subscription"))) {
            return new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                    "Twelve Data reconoce «" + symbol + "», pero su histórico requiere un plan con acceso a este instrumento. "
                            + "Aparecer en el buscador no garantiza acceso con tu clave. Revisa tu plan o elige otra referencia; puedes mantener el activo sin histórico.");
        }
        // A provider 401 is not an expired Trackinv session: returning 401 would incorrectly log out the user.
        return switch (code) {
            case 401 -> new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Twelve Data rechaza la clave API configurada. Revisa TWELVE_DATA_API_KEY y reinicia el backend.");
            case 403 -> new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                    "Twelve Data no autoriza el histórico de «" + symbol + "» para la clave o plan configurado. Revisa el acceso o elige otra referencia.");
            case 404 -> new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                    "Twelve Data no reconoce «" + symbol + "» como símbolo con histórico. El catálogo del buscador no garantiza cobertura histórica; comprueba el ticker y su mercado. Un ISIN tampoco garantiza disponibilidad.");
            case 400 -> new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                    "Twelve Data no acepta la consulta de «" + symbol + "». Comprueba el símbolo y el mercado seleccionados.");
            case 429 -> new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
                    "Se ha alcanzado el límite de consultas de Twelve Data. Espera antes de volver a consultar históricos.");
            default -> new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                    "Twelve Data no ha podido devolver el histórico de «" + symbol + "». Inténtalo más tarde.");
        };
    }

    private PriceSeries fromCache(String symbol, String fallbackCurrency, List<MarketDailyPrice> cached) {
        if (cached.isEmpty()) throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                "No cached market prices are available for " + symbol);
        MarketSymbolMetadata metadata = marketSymbolMetadataRepository.findById(symbol).orElse(null);
        String currency = metadata == null ? null : metadata.getCurrency();
        if (currency == null || currency.isBlank()) currency = cached.get(0).getCurrency();
        if (currency == null || currency.isBlank()) currency = fallbackCurrency;
        String name = metadata == null || metadata.getName() == null ? symbol : metadata.getName();
        String exchange = metadata == null || metadata.getExchange() == null ? "" : metadata.getExchange();
        String sourceCurrency = currency;
        List<MarketPricePoint> prices = cached.stream().filter(row -> sourceCurrency.equalsIgnoreCase(row.getCurrency()))
                .map(row -> new MarketPricePoint(row.getPriceDate(), row.getClose())).toList();
        return new PriceSeries(name, exchange, currency.toUpperCase(Locale.ROOT), prices,
                metadata == null ? null : metadata.getHistoryWarning());
    }

    private void saveSeries(String symbol, PriceSeries series) {
        LocalDateTime fetchedAt = LocalDateTime.now();
        Map<LocalDate, MarketDailyPrice> existingByDate = new HashMap<>();
        marketDailyPriceRepository.findBySymbolOrderByPriceDateAsc(symbol)
                .stream().filter(row -> series.currency().equalsIgnoreCase(row.getCurrency()))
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

    private void saveMetadata(String symbol, PriceSeries series, boolean fullRefresh) {
        MarketSymbolMetadata metadata = marketSymbolMetadataRepository.findById(symbol)
                .orElseGet(() -> new MarketSymbolMetadata(symbol, series.name(), series.exchange(),
                        series.currency(), LocalDateTime.now()));
        metadata.update(series.name(), series.exchange(), series.currency(), LocalDateTime.now());
        metadata.setLastError(null);
        if (fullRefresh || series.warning() != null) metadata.setHistoryWarning(series.warning());
        marketSymbolMetadataRepository.save(metadata);
    }

    private void recordFailure(String symbol, RuntimeException exception) {
        try {
            marketSymbolMetadataRepository.findById(symbol).ifPresent(metadata -> {
                String reason = exception instanceof ResponseStatusException status ? status.getReason()
                        : "No se ha podido actualizar la caché de cotizaciones. Revisa el registro del backend.";
                // Only our sanitized errors are persisted; never raw provider exceptions or URLs.
                metadata.setLastError(reason == null ? "No se pudo consultar el histórico." : reason.substring(0, Math.min(1000, reason.length())));
                marketSymbolMetadataRepository.save(metadata);
            });
        } catch (DataAccessException ignored) {
            // Preserve the original failure when the cache database is itself unavailable.
        }
    }

    private void markAttempt(String symbol, String fallbackCurrency) {
        MarketSymbolMetadata metadata = marketSymbolMetadataRepository.findById(symbol)
                .orElseGet(() -> new MarketSymbolMetadata(symbol, symbol, "", fallbackCurrency, LocalDateTime.now()));
        metadata.markAttempt(LocalDateTime.now());
        marketSymbolMetadataRepository.save(metadata);
    }

    private MarketHistoryResponse toResponse(String symbol, String marketName, PriceSeries sourceSeries,
                                             String targetCurrency, List<MarketPricePoint> prices) {
        return toResponse(symbol, marketName, sourceSeries, targetCurrency, prices, warnings(sourceSeries));
    }

    private List<String> warnings(PriceSeries... series) {
        return java.util.Arrays.stream(series).map(PriceSeries::warning).filter(java.util.Objects::nonNull).distinct().toList();
    }

    private MarketHistoryResponse toResponse(String symbol, String marketName, PriceSeries sourceSeries,
                                             String targetCurrency, List<MarketPricePoint> prices, List<String> warnings) {
        if (prices.isEmpty()) {
            return new MarketHistoryResponse(symbol, marketName, sourceSeries.exchange(),
                    sourceSeries.currency(), targetCurrency, prices, null, null, null, null, warnings);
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
                dailyChange, dailyChangePercent, warnings);
    }

    private String resolveMarketName(String symbol, PriceSeries series) {
        String cacheKey = symbol.toUpperCase(Locale.ROOT) + "|" + series.exchange().toUpperCase(Locale.ROOT);
        return marketNames.computeIfAbsent(cacheKey, ignored -> {
            // Shared market metadata must never contain a user's private asset label.
            String name = searchMarketName(symbol, series.exchange(), symbol);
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

    private record PriceSeries(String name, String exchange, String currency, List<MarketPricePoint> prices, String warning) { }
}
