
package com.trackinv.repository;

import com.trackinv.model.InvestmentTransaction;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface InvestmentTransactionRepository
        extends JpaRepository<InvestmentTransaction, Long> {

    List<InvestmentTransaction> findByAssetIdOrderByDateDescTimeDescIdDesc(Long assetId);

    List<InvestmentTransaction> findByAssetIdOrderByDateAscTimeAscIdAsc(Long assetId);

    List<InvestmentTransaction> findAllByOrderByDateDescTimeDescIdDesc();

    @Query("select transaction from InvestmentTransaction transaction join fetch transaction.asset")
    List<InvestmentTransaction> findAllWithAsset();

    boolean existsByAssetId(Long assetId);

    boolean existsByImportReferenceInAndAssetPortfolioId(List<String> importReferences, Long portfolioId);

    Optional<InvestmentTransaction> findByIdAndAssetPortfolioId(Long id, Long portfolioId);

    List<InvestmentTransaction> findAllByAssetPortfolioIdOrderByDateDescTimeDescIdDesc(Long portfolioId);

    @Query("select transaction from InvestmentTransaction transaction join fetch transaction.asset asset where asset.portfolio.id = :portfolioId")
    List<InvestmentTransaction> findAllWithAssetByPortfolioId(Long portfolioId);

    @Modifying
    @Query("""
            delete from InvestmentTransaction transaction
            where transaction.asset.id in (select asset.id from Asset asset where asset.portfolio.id = :portfolioId)
            """)
    void deleteForPortfolio(Long portfolioId);
}
