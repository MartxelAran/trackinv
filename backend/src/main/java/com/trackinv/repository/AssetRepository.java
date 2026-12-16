
package com.trackinv.repository;

import com.trackinv.model.Asset;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.List;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import com.trackinv.model.Portfolio;

public interface AssetRepository extends JpaRepository<Asset, Long> {

    List<Asset> findAllByPortfolioId(Long portfolioId);
    Optional<Asset> findByIdAndPortfolioId(Long id, Long portfolioId);
    Optional<Asset> findByIdentifierIgnoreCaseAndPlatformIgnoreCaseAndPortfolioId(String identifier, String platform, Long portfolioId);
    List<Asset> findAllByIdentifierIgnoreCaseAndPlatformIgnoreCaseAndPortfolioId(String identifier, String platform, Long portfolioId);

    @Modifying
    @Query("update Asset asset set asset.portfolio = :portfolio where asset.portfolio is null")
    int assignLegacyAssets(Portfolio portfolio);

    @Modifying
    @Query("delete from Asset asset where asset.portfolio.id = :portfolioId")
    void deleteForPortfolio(Long portfolioId);
}
