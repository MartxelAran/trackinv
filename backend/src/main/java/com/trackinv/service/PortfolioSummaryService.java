package com.trackinv.service;

import com.trackinv.dto.PortfolioPositionResponse;
import com.trackinv.dto.PortfolioSummaryResponse;
import com.trackinv.model.Asset;
import com.trackinv.model.InvestmentTransaction;
import com.trackinv.model.TransactionType;
import com.trackinv.repository.AssetRepository;
import com.trackinv.repository.InvestmentTransactionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class PortfolioSummaryService {

    private static final BigDecimal ZERO = BigDecimal.ZERO;

    private final AssetRepository assetRepository;
    private final InvestmentTransactionRepository transactionRepository;
    private final PortfolioContext portfolioContext;

    public PortfolioSummaryService(AssetRepository assetRepository,
                                   InvestmentTransactionRepository transactionRepository, PortfolioContext portfolioContext) {
        this.assetRepository = assetRepository;
        this.transactionRepository = transactionRepository;
        this.portfolioContext = portfolioContext;
    }

    @Transactional(readOnly = true)
    public PortfolioSummaryResponse getSummary() {
        Map<Long, Position> positions = new LinkedHashMap<>();
        assetRepository.findAllByPortfolioId(portfolioContext.id()).forEach(asset -> positions.put(asset.getId(), new Position(asset)));

        for (InvestmentTransaction transaction : transactionRepository.findAllWithAssetByPortfolioId(portfolioContext.id())) {
            Position position = positions.get(transaction.getAsset().getId());
            if (position == null) continue;
            position.add(transaction);
        }

        List<PortfolioPositionResponse> positionResponses = positions.values().stream()
                .map(Position::toResponse)
                .toList();
        Map<String, CurrencyTotals> totals = new LinkedHashMap<>();
        positions.values().forEach(position -> totals.computeIfAbsent(position.asset.getCurrency(), CurrencyTotals::new)
                .add(position));

        return new PortfolioSummaryResponse(positionResponses, totals.values().stream()
                .map(CurrencyTotals::toResponse).toList());
    }

    private static class Position {
        private final Asset asset;
        private BigDecimal quantity = ZERO;
        private BigDecimal purchases = ZERO;
        private BigDecimal saleProceeds = ZERO;
        private boolean quantityComplete = true;
        private boolean estimatedAmountsIncluded;
        private boolean hasTrades;

        private Position(Asset asset) { this.asset = asset; }

        private void add(InvestmentTransaction transaction) {
            if (transaction.getType() != TransactionType.BUY && transaction.getType() != TransactionType.SELL) return;
            hasTrades = true;
            if (transaction.getQuantity() == null) {
                quantityComplete = false;
            } else if (transaction.getType() == TransactionType.BUY) {
                quantity = quantity.add(transaction.getQuantity());
            } else {
                quantity = quantity.subtract(transaction.getQuantity());
            }
            if (transaction.getType() == TransactionType.BUY) purchases = purchases.add(transaction.getTotalAmount());
            else saleProceeds = saleProceeds.add(transaction.getTotalAmount());
            estimatedAmountsIncluded |= transaction.isTotalAmountEstimated();
        }

        private BigDecimal netInvested() { return purchases.subtract(saleProceeds); }

        private PortfolioPositionResponse toResponse() {
            return new PortfolioPositionResponse(asset.getId(), asset.getName(), asset.getPlatform(), asset.getCurrency(),
                    quantity, purchases, saleProceeds, netInvested(), quantityComplete, estimatedAmountsIncluded);
        }
    }

    private static class CurrencyTotals {
        private final String currency;
        private BigDecimal purchases = ZERO;
        private BigDecimal saleProceeds = ZERO;

        private CurrencyTotals(String currency) { this.currency = currency; }

        private void add(Position position) {
            purchases = purchases.add(position.purchases);
            saleProceeds = saleProceeds.add(position.saleProceeds);
        }

        private PortfolioSummaryResponse.CurrencyPortfolioTotals toResponse() {
            return new PortfolioSummaryResponse.CurrencyPortfolioTotals(currency, purchases, saleProceeds,
                    purchases.subtract(saleProceeds));
        }
    }
}
