package com.trackinv.repository;
import com.trackinv.model.WatchlistItem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import java.util.*;
public interface WatchlistItemRepository extends JpaRepository<WatchlistItem, Long> {
    List<WatchlistItem> findByPortfolioIdOrderByCreatedAtDescIdDesc(Long portfolioId);
    Optional<WatchlistItem> findByIdAndPortfolioId(Long id, Long portfolioId);
    boolean existsByPortfolioIdAndSymbolAndCurrency(Long portfolioId, String symbol, String currency);

    @Modifying
    @Query("delete from WatchlistItem item where item.portfolio.id = :portfolioId")
    void deleteForPortfolio(Long portfolioId);
}
