package com.trackinv.service;

import com.trackinv.dto.MarketHistoryResponse;
import com.trackinv.dto.MarketPricePoint;
import com.trackinv.dto.PortfolioAnalysisResponse;
import com.trackinv.model.Asset;
import com.trackinv.model.InvestmentTransaction;
import com.trackinv.model.TransactionType;
import com.trackinv.repository.AssetRepository;
import com.trackinv.repository.InvestmentTransactionRepository;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class PortfolioAnalysisService {
    private static final BigDecimal ZERO = BigDecimal.ZERO;
    private final AssetRepository assetRepository;
    private final InvestmentTransactionRepository transactionRepository;
    private final MarketDataService marketDataService;
    private final PortfolioContext portfolioContext;

    public PortfolioAnalysisService(AssetRepository assetRepository,
                                    InvestmentTransactionRepository transactionRepository,
                                    MarketDataService marketDataService, PortfolioContext portfolioContext) {
        this.assetRepository = assetRepository;
        this.transactionRepository = transactionRepository;
        this.marketDataService = marketDataService;
        this.portfolioContext = portfolioContext;
    }

    public PortfolioAnalysisResponse getAnalysis() {
        Map<Long, Position> positions = new LinkedHashMap<>();
        assetRepository.findAllByPortfolioId(portfolioContext.id()).forEach(asset -> positions.put(asset.getId(), new Position(asset)));
        for (InvestmentTransaction transaction : transactionRepository.findAllWithAssetByPortfolioId(portfolioContext.id())) {
            Position position = positions.get(transaction.getAsset().getId());
            if (position != null) position.add(transaction);
        }

        List<PortfolioAnalysisResponse.PositionAnalysis> rows = positions.values().stream()
                .map(this::valuePosition).toList();
        Map<String, CurrencyTotals> totals = new LinkedHashMap<>();
        Map<String, BigDecimal> typeValues = new LinkedHashMap<>();
        Map<String, BigDecimal> platformValues = new LinkedHashMap<>();
        for (var row : rows) {
            CurrencyTotals total = totals.computeIfAbsent(row.currency(), ignored -> new CurrencyTotals());
            total.add(row);
            if (row.valued() && row.marketValue().signum() > 0) {
                typeValues.merge(row.currency() + "|" + row.assetType(), row.marketValue(), BigDecimal::add);
                platformValues.merge(row.currency() + "|" + row.platform(), row.marketValue(), BigDecimal::add);
            }
        }

        List<PortfolioAnalysisResponse.CurrencySummary> summaries = totals.entrySet().stream()
                .map(entry -> entry.getValue().toResponse(entry.getKey())).toList();
        return new PortfolioAnalysisResponse(summaries, rows,
                breakdowns(typeValues, totals), breakdowns(platformValues, totals));
    }

    private PortfolioAnalysisResponse.PositionAnalysis valuePosition(Position position) {
        BigDecimal estimatedUnitPrice = null;
        BigDecimal marketValue = ZERO;
        LocalDate priceDate = null;
        List<String> valuationWarnings = List.of();
        boolean valued = position.quantity.signum() <= 0 && position.quantityComplete;
        if (position.quantity.signum() > 0 && position.asset.getMarketSymbol() != null
                && !position.asset.getMarketSymbol().isBlank() && position.quantityComplete) {
            try {
                MarketHistoryResponse history = marketDataService.getHistoryForValuation(
                        position.asset.getId(), position.asset.getCurrency());
                priceDate = history.latestDate();
                valuationWarnings = history.warnings();
                EstimatedValuation estimate = estimateFromReference(position, history);
                if (estimate != null) {
                    estimatedUnitPrice = estimate.unitPrice();
                    marketValue = estimate.value();
                    valued = true;
                }
            } catch (RuntimeException ignored) {
                // Keep the position visible and mark it unvalued when its quote is unavailable.
            }
        }
        BigDecimal gainLoss = marketValue.add(position.saleProceeds).add(position.dividends)
                .subtract(position.purchases).subtract(position.fees);
        return new PortfolioAnalysisResponse.PositionAnalysis(position.asset.getId(), position.asset.getName(),
                position.asset.getAssetType().name(), position.asset.getPlatform(), position.asset.getCurrency(),
                position.quantity, estimatedUnitPrice, marketValue, position.purchases, position.saleProceeds,
                position.dividends, position.fees, gainLoss, valued, position.estimatedAmountsIncluded,
                position.quantityComplete, priceDate, valuationWarnings);
    }

    /**
     * A selected market symbol may be a similar ETF rather than the held fund itself.
     * Its raw quote therefore cannot be multiplied by the held units. Instead, apply
     * the reference ETF's price return since each remaining buy lot to that lot's
     * recorded acquisition value. The result is explicitly an estimate, not a quote
     * or official valuation of the held instrument.
     */
    private EstimatedValuation estimateFromReference(Position position, MarketHistoryResponse history) {
        if (history.latestClose() == null || history.prices().isEmpty()) return null;
        List<MarketPricePoint> prices = history.prices();
        Deque<Lot> lots = new ArrayDeque<>();
        List<InvestmentTransaction> trades = position.trades.stream()
                .filter(transaction -> transaction.getType() == TransactionType.BUY
                        || transaction.getType() == TransactionType.SELL)
                .sorted(Comparator.comparing(InvestmentTransaction::getDate)
                        .thenComparing(InvestmentTransaction::getTime)
                        .thenComparing(transaction -> transaction.getId() == null ? 0L : transaction.getId()))
                .toList();

        for (InvestmentTransaction trade : trades) {
            if (trade.getQuantity() == null) return null;
            if (trade.getType() == TransactionType.BUY) {
                BigDecimal referenceAtPurchase = closeAtOrBefore(prices, trade.getDate());
                if (referenceAtPurchase == null || referenceAtPurchase.signum() <= 0) return null;
                BigDecimal unitCost = trade.getUnitPrice();
                if (unitCost == null) {
                    unitCost = trade.getTotalAmount().divide(trade.getQuantity(), 12, RoundingMode.HALF_UP);
                }
                lots.addLast(new Lot(trade.getQuantity(), unitCost, referenceAtPurchase));
            } else {
                BigDecimal toSell = trade.getQuantity();
                while (toSell.signum() > 0 && !lots.isEmpty()) {
                    Lot lot = lots.peekFirst();
                    BigDecimal sold = lot.quantity().min(toSell);
                    lot.reduce(sold);
                    toSell = toSell.subtract(sold);
                    if (lot.quantity().signum() == 0) lots.removeFirst();
                }
                if (toSell.signum() > 0) return null;
            }
        }

        BigDecimal estimatedValue = BigDecimal.ZERO;
        for (Lot lot : lots) {
            estimatedValue = estimatedValue.add(lot.quantity().multiply(lot.acquisitionUnitPrice())
                    .multiply(history.latestClose()).divide(lot.referencePriceAtPurchase(), 16, RoundingMode.HALF_UP));
        }
        estimatedValue = estimatedValue.setScale(2, RoundingMode.HALF_UP);
        BigDecimal estimatedUnitPrice = estimatedValue.divide(position.quantity, 12, RoundingMode.HALF_UP);
        return new EstimatedValuation(estimatedValue, estimatedUnitPrice);
    }

    private BigDecimal closeAtOrBefore(List<MarketPricePoint> prices, LocalDate date) {
        BigDecimal close = null;
        for (MarketPricePoint point : prices) {
            if (point.date().isAfter(date)) break;
            close = point.close();
        }
        return close;
    }

    private List<PortfolioAnalysisResponse.Breakdown> breakdowns(Map<String, BigDecimal> values,
                                                                  Map<String, CurrencyTotals> totals) {
        return values.entrySet().stream().map(entry -> {
            String[] key = entry.getKey().split("\\|", 2);
            BigDecimal sum = totals.get(key[0]).marketValue;
            BigDecimal weight = sum.signum() == 0 ? ZERO : entry.getValue()
                    .divide(sum, 8, RoundingMode.HALF_UP).multiply(BigDecimal.valueOf(100))
                    .setScale(2, RoundingMode.HALF_UP);
            return new PortfolioAnalysisResponse.Breakdown(key[0], key[1], entry.getValue(), weight);
        }).toList();
    }

    private static class Position {
        private final Asset asset;
        private BigDecimal quantity = ZERO;
        private BigDecimal purchases = ZERO;
        private BigDecimal saleProceeds = ZERO;
        private BigDecimal dividends = ZERO;
        private BigDecimal fees = ZERO;
        private boolean quantityComplete = true;
        private boolean estimatedAmountsIncluded;
        private final List<InvestmentTransaction> trades = new ArrayList<>();

        private Position(Asset asset) { this.asset = asset; }

        private void add(InvestmentTransaction transaction) {
            trades.add(transaction);
            switch (transaction.getType()) {
                case BUY -> {
                    if (transaction.getQuantity() == null) quantityComplete = false;
                    else quantity = quantity.add(transaction.getQuantity());
                    purchases = purchases.add(transaction.getTotalAmount());
                }
                case SELL -> {
                    if (transaction.getQuantity() == null) quantityComplete = false;
                    else quantity = quantity.subtract(transaction.getQuantity());
                    saleProceeds = saleProceeds.add(transaction.getTotalAmount());
                }
                case DIVIDEND -> dividends = dividends.add(transaction.getTotalAmount());
                case FEE -> fees = fees.add(transaction.getTotalAmount());
            }
            estimatedAmountsIncluded |= transaction.isTotalAmountEstimated();
        }
    }

    private record EstimatedValuation(BigDecimal value, BigDecimal unitPrice) { }

    private static class Lot {
        private BigDecimal quantity;
        private final BigDecimal acquisitionUnitPrice;
        private final BigDecimal referencePriceAtPurchase;

        private Lot(BigDecimal quantity, BigDecimal acquisitionUnitPrice, BigDecimal referencePriceAtPurchase) {
            this.quantity = quantity;
            this.acquisitionUnitPrice = acquisitionUnitPrice;
            this.referencePriceAtPurchase = referencePriceAtPurchase;
        }

        private BigDecimal quantity() { return quantity; }
        private BigDecimal acquisitionUnitPrice() { return acquisitionUnitPrice; }
        private BigDecimal referencePriceAtPurchase() { return referencePriceAtPurchase; }
        private void reduce(BigDecimal amount) { quantity = quantity.subtract(amount); }
    }

    private static class CurrencyTotals {
        private BigDecimal marketValue = ZERO;
        private BigDecimal purchases = ZERO;
        private BigDecimal saleProceeds = ZERO;
        private BigDecimal dividends = ZERO;
        private BigDecimal fees = ZERO;
        private BigDecimal gainLoss = ZERO;
        private int valuedPositions;
        private int unvaluedPositions;
        private boolean estimatedAmountsIncluded;
        private boolean quantitiesComplete = true;

        private void add(PortfolioAnalysisResponse.PositionAnalysis row) {
            if (row.quantity().signum() > 0) {
                if (row.valued()) valuedPositions++;
                else unvaluedPositions++;
            }
            if (row.valued()) marketValue = marketValue.add(row.marketValue());
            purchases = purchases.add(row.purchases());
            saleProceeds = saleProceeds.add(row.saleProceeds());
            dividends = dividends.add(row.dividends());
            fees = fees.add(row.fees());
            gainLoss = gainLoss.add(row.gainLoss());
            estimatedAmountsIncluded |= row.estimatedAmountsIncluded();
            quantitiesComplete &= row.quantityComplete();
        }

        private PortfolioAnalysisResponse.CurrencySummary toResponse(String currency) {
            BigDecimal simpleReturn = purchases.signum() == 0 ? null : gainLoss
                    .divide(purchases, 8, RoundingMode.HALF_UP).multiply(BigDecimal.valueOf(100))
                    .setScale(2, RoundingMode.HALF_UP);
            return new PortfolioAnalysisResponse.CurrencySummary(currency, marketValue, purchases, saleProceeds,
                    dividends, fees, gainLoss, simpleReturn, valuedPositions, unvaluedPositions,
                    estimatedAmountsIncluded, quantitiesComplete);
        }
    }
}
