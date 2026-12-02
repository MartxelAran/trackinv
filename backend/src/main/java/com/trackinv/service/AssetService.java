package com.trackinv.service;

import com.trackinv.dto.AssetRequest;
import com.trackinv.dto.AssetResponse;
import com.trackinv.model.Asset;
import com.trackinv.repository.AssetRepository;
import com.trackinv.repository.InvestmentTransactionRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@Service
public class AssetService {

    private final AssetRepository assetRepository;
    private final InvestmentTransactionRepository transactionRepository;
    private final PortfolioContext portfolioContext;
    private final MarketDataService marketData;

    public AssetService(AssetRepository assetRepository,
                        InvestmentTransactionRepository transactionRepository, PortfolioContext portfolioContext,
                        MarketDataService marketData) {
        this.assetRepository = assetRepository;
        this.transactionRepository = transactionRepository;
        this.portfolioContext = portfolioContext;
        this.marketData = marketData;
    }

    @Transactional(readOnly = true)
    public List<AssetResponse> findAll() {
        return assetRepository.findAllByPortfolioId(portfolioContext.id()).stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public AssetResponse findById(Long id) {
        return toResponse(getAsset(id));
    }

    @Transactional
    public AssetResponse create(AssetRequest request) {
        Asset asset = new Asset();
        asset.setPortfolio(portfolioContext.portfolio());
        apply(request, asset);
        return toResponse(assetRepository.save(asset));
    }

    @Transactional
    public AssetResponse update(Long id, AssetRequest request) {
        Asset asset = getAsset(id);
        apply(request, asset);
        return toResponse(assetRepository.save(asset));
    }

    @Transactional
    public void delete(Long id) {
        Asset asset = getAsset(id);
        if (transactionRepository.existsByAssetId(id)) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Cannot delete an asset that has investment transactions"
            );
        }
        assetRepository.delete(asset);
    }

    private Asset getAsset(Long id) {
        return assetRepository.findByIdAndPortfolioId(id, portfolioContext.id()).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Asset not found"));
    }

    private void apply(AssetRequest request, Asset asset) {
        String reference = request.marketSymbol() == null || request.marketSymbol().isBlank()
                ? null : request.marketSymbol().trim().toUpperCase(java.util.Locale.ROOT);
        if (reference != null && !reference.equalsIgnoreCase(asset.getMarketSymbol())) {
            // Validate before modifying the managed entity, preserving the previous reference on failure.
            marketData.checkReference(reference, request.currency());
        }
        asset.setName(request.name().trim());
        asset.setIdentifier(request.identifier() == null ? null : request.identifier().trim());
        asset.setMarketSymbol(reference);
        asset.setAssetType(request.assetType());
        asset.setPlatform(request.platform().trim());
        asset.setCurrency(request.currency());
    }

    private AssetResponse toResponse(Asset asset) {
        return new AssetResponse(
                asset.getId(),
                asset.getName(),
                asset.getIdentifier(),
                asset.getMarketSymbol(),
                asset.getAssetType(),
                asset.getPlatform(),
                asset.getCurrency(),
                asset.getCreatedAt()
        );
    }
}
