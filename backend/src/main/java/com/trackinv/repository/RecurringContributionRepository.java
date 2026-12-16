package com.trackinv.repository;

import com.trackinv.model.RecurringContribution;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import java.util.List;
import java.util.Optional;

public interface RecurringContributionRepository extends JpaRepository<RecurringContribution, Long> {
    List<RecurringContribution> findByPortfolioIdOrderByIdAsc(Long portfolioId);
    Optional<RecurringContribution> findByIdAndPortfolioId(Long id, Long portfolioId);

    @Modifying
    @Query("delete from RecurringContribution plan where plan.portfolio.id = :portfolioId")
    void deleteForPortfolio(Long portfolioId);
}
