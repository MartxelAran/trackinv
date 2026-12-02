package com.trackinv.service;

import com.trackinv.dto.*;
import com.trackinv.dto.PortfolioAnalysisResponse.PositionAnalysis;
import com.trackinv.dto.PortfolioPlanResponse.*;
import com.trackinv.model.Asset;
import com.trackinv.repository.AssetRepository;
import com.trackinv.repository.PortfolioRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class PortfolioPlanningService {
    private static final BigDecimal HUNDRED = new BigDecimal("100");
    private static final BigDecimal ZERO = BigDecimal.ZERO;
    private final PortfolioContext context;
    private final PortfolioRepository portfolios;
    private final AssetRepository assets;
    private final PortfolioSummaryService summaries;
    private final PortfolioAnalysisService analysis;

    public PortfolioPlanningService(PortfolioContext context, PortfolioRepository portfolios, AssetRepository assets,
                                    PortfolioSummaryService summaries, PortfolioAnalysisService analysis) {
        this.context = context; this.portfolios = portfolios; this.assets = assets;
        this.summaries = summaries; this.analysis = analysis;
    }

    @Transactional
    public void saveGoal(PortfolioGoalRequest request) {
        var portfolio = context.portfolio();
        if ((request.amount() == null) != (request.date() == null)) {
            throw bad("Indica importe y fecha para el objetivo, o retira ambos para eliminarlo.");
        }
        portfolio.setGoalAmount(request.amount());
        portfolio.setGoalDate(request.date());
        portfolio.setGoalCurrency(request.currency());
        portfolios.save(portfolio);
    }

    @Transactional
    public void saveAllocation(AllocationRequest request) {
        List<Asset> owned = assets.findAllByPortfolioId(context.id());
        Map<Long, Asset> byId = owned.stream().collect(Collectors.toMap(Asset::getId, Function.identity()));
        Set<Long> seen = new HashSet<>();
        BigDecimal sum = ZERO;
        for (var weight : request.weights()) {
            Asset asset = byId.get(weight.assetId());
            if (asset == null || !request.currency().equals(asset.getCurrency())) {
                throw bad("Todos los activos deben pertenecer a la cartera activa y a la divisa seleccionada.");
            }
            if (!seen.add(weight.assetId())) throw bad("Un activo no puede aparecer más de una vez.");
            sum = sum.add(weight.percent());
        }
        if (!request.weights().isEmpty() && sum.compareTo(HUNDRED) != 0) {
            throw bad("Los porcentajes objetivo deben sumar exactamente 100 % por divisa.");
        }
        // An empty list explicitly removes this currency's allocation; other currencies are preserved.
        owned.stream().filter(asset -> request.currency().equals(asset.getCurrency())).forEach(asset -> asset.setTargetWeight(null));
        request.weights().forEach(weight -> byId.get(weight.assetId()).setTargetWeight(weight.percent()));
        assets.saveAll(owned.stream().filter(asset -> request.currency().equals(asset.getCurrency())).toList());
    }

    public PortfolioPlanResponse getPlan() {
        var portfolio = context.portfolio();
        String currency = portfolio.getGoalCurrency() == null ? "EUR" : portfolio.getGoalCurrency();
        var summary = summaries.getSummary();
        var positions = analysis.getAnalysis().positions();
        var currencyPositions = summary.positions().stream().filter(row -> currency.equals(row.currency())).toList();
        BigDecimal net = currencyPositions.stream().map(PortfolioPositionResponse::netInvested).reduce(ZERO, BigDecimal::add);
        boolean estimated = currencyPositions.stream().anyMatch(PortfolioPositionResponse::estimatedAmountsIncluded);
        BigDecimal amount = portfolio.getGoalAmount();
        LocalDate date = portfolio.getGoalDate();
        BigDecimal remaining = amount == null ? null : amount.subtract(net).max(ZERO).setScale(2, RoundingMode.HALF_UP);
        boolean overdue = date != null && date.isBefore(LocalDate.now()) && remaining.signum() > 0;
        Long months = date == null || date.isBefore(LocalDate.now()) ? null
                : ChronoUnit.MONTHS.between(YearMonth.now(), YearMonth.from(date)) + 1;
        BigDecimal monthly = remaining != null && remaining.signum() == 0 ? ZERO.setScale(2)
                : months == null ? null : remaining.divide(BigDecimal.valueOf(months), 2, RoundingMode.CEILING);
        var selected = positions.stream().filter(row -> currency.equals(row.currency())).toList();
        boolean complete = selected.stream().allMatch(this::hasRecentValuation);
        BigDecimal marketValue = complete ? selected.stream().map(PositionAnalysis::marketValue).reduce(ZERO, BigDecimal::add) : null;
        Goal goal = new Goal(amount, date, currency, net, estimated,
                amount == null ? null : net.max(ZERO).multiply(HUNDRED).divide(amount, 2, RoundingMode.HALF_UP),
                remaining, months, monthly, overdue, marketValue, complete);
        Map<Long, Asset> owned = assets.findAllByPortfolioId(context.id()).stream()
                .collect(Collectors.toMap(Asset::getId, Function.identity()));
        Map<String, List<PositionAnalysis>> groups = positions.stream().collect(Collectors.groupingBy(
                PositionAnalysis::currency, TreeMap::new, Collectors.toList()));
        return new PortfolioPlanResponse(goal, groups.entrySet().stream()
                .map(entry -> allocation(entry.getKey(), entry.getValue(), owned)).toList());
    }

    private Allocation allocation(String currency, List<PositionAnalysis> positions, Map<Long, Asset> owned) {
        BigDecimal sum = positions.stream().map(row -> weight(owned.get(row.assetId()))).reduce(ZERO, BigDecimal::add);
        boolean configured = positions.stream().anyMatch(row -> owned.get(row.assetId()).getTargetWeight() != null);
        Set<String> warnings = new LinkedHashSet<>();
        if (!configured) warnings.add("Define una distribución objetivo para esta divisa.");
        else if (sum.compareTo(HUNDRED) != 0) warnings.add("La distribución guardada ya no suma 100 %. Revísala tras los cambios de activos.");
        boolean complete = true;
        for (var row : positions) {
            if (!row.valued() || !row.quantityComplete()) {
                complete = false; warnings.add("Falta una valoración o la cantidad completa de «" + row.assetName() + "».");
            } else if (row.quantity().signum() > 0 && (row.priceDate() == null
                    || row.priceDate().isBefore(LocalDate.now().minusDays(7)) || row.priceDate().isAfter(LocalDate.now()))) {
                complete = false; warnings.add("«" + row.assetName() + "» no tiene una cotización de los últimos 7 días.");
            }
            if (row.valuationWarnings() != null) warnings.addAll(row.valuationWarnings());
        }
        BigDecimal total = complete ? positions.stream().map(PositionAnalysis::marketValue).reduce(ZERO, BigDecimal::add) : null;
        if (complete && total.signum() <= 0) warnings.add("No hay una posición con valor positivo para rebalancear.");
        boolean ready = configured && sum.compareTo(HUNDRED) == 0 && complete && total.signum() > 0;
        Map<Long, BigDecimal> desired = new HashMap<>();
        if (ready) {
            for (var row : positions) desired.put(row.assetId(), total.multiply(weight(owned.get(row.assetId())))
                    .divide(HUNDRED, 2, RoundingMode.DOWN));
            BigDecimal residual = total.subtract(desired.values().stream().reduce(ZERO, BigDecimal::add));
            // Largest remainder method: distribute leftover cents without negative target values.
            final BigDecimal base = total;
            var ordered = positions.stream().sorted(Comparator
                    .comparing((PositionAnalysis row) -> base.multiply(weight(owned.get(row.assetId())))
                            .divide(HUNDRED).subtract(desired.get(row.assetId()))).reversed()
                    .thenComparing(PositionAnalysis::assetId)).toList();
            int cents = residual.movePointRight(2).intValueExact();
            for (int i = 0; i < cents; i++) desired.merge(ordered.get(i).assetId(), new BigDecimal("0.01"), BigDecimal::add);
        }
        final BigDecimal totalValue = total;
        List<Row> rows = positions.stream().map(row -> {
            BigDecimal target = weight(owned.get(row.assetId()));
            BigDecimal current = totalValue == null || totalValue.signum() <= 0 ? null
                    : row.marketValue().multiply(HUNDRED).divide(totalValue, 2, RoundingMode.HALF_UP);
            return new Row(row.assetId(), row.assetName(), row.platform(), owned.get(row.assetId()).getTargetWeight(),
                    row.valued() && row.quantityComplete() ? row.marketValue() : null, current,
                    current == null || !configured ? null : current.subtract(target), desired.get(row.assetId()),
                    ready ? desired.get(row.assetId()).subtract(row.marketValue()).setScale(2, RoundingMode.HALF_UP) : null,
                    row.priceDate());
        }).toList();
        return new Allocation(currency, configured, ready, total, List.copyOf(warnings), rows);
    }

    private BigDecimal weight(Asset asset) { return asset.getTargetWeight() == null ? ZERO : asset.getTargetWeight(); }
    private boolean hasRecentValuation(PositionAnalysis row) {
        return row.valued() && row.quantityComplete() && (row.quantity().signum() == 0
                || row.priceDate() != null && !row.priceDate().isBefore(LocalDate.now().minusDays(7))
                && !row.priceDate().isAfter(LocalDate.now()));
    }
    private ResponseStatusException bad(String message) { return new ResponseStatusException(HttpStatus.BAD_REQUEST, message); }
}
