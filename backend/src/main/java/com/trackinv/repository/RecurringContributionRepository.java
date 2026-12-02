package com.trackinv.repository;

import com.trackinv.model.RecurringContribution;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface RecurringContributionRepository extends JpaRepository<RecurringContribution, Long> {
    List<RecurringContribution> findByPortfolioIdOrderByIdAsc(Long portfolioId);
    Optional<RecurringContribution> findByIdAndPortfolioId(Long id, Long portfolioId);
}
