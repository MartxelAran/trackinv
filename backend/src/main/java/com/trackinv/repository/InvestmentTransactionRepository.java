
package com.trackinv.repository;

import com.trackinv.model.InvestmentTransaction;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface InvestmentTransactionRepository
        extends JpaRepository<InvestmentTransaction, Long> {

    List<InvestmentTransaction> findByAssetIdOrderByDateDescTimeDescIdDesc(Long assetId);

    List<InvestmentTransaction> findByAssetIdOrderByDateAscTimeAscIdAsc(Long assetId);

    List<InvestmentTransaction> findAllByOrderByDateDescTimeDescIdDesc();

    @Query("select transaction from InvestmentTransaction transaction join fetch transaction.asset")
    List<InvestmentTransaction> findAllWithAsset();

    boolean existsByAssetId(Long assetId);

    boolean existsByImportReference(String importReference);
}
