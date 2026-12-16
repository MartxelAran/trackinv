package com.trackinv.repository;

import com.trackinv.model.ContributionCompletion;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface ContributionCompletionRepository extends JpaRepository<ContributionCompletion, Long> {
    List<ContributionCompletion> findByPlanPortfolioId(Long portfolioId);
    @Query("select completion from ContributionCompletion completion join fetch completion.plan plan join fetch completion.transaction transaction join fetch transaction.asset where plan.portfolio.id = :portfolioId and completion.month = :month")
    List<ContributionCompletion> findForMonth(Long portfolioId, LocalDate month);
    Optional<ContributionCompletion> findByPlanIdAndMonth(Long planId, LocalDate month);
    boolean existsByTransactionId(Long transactionId);
    void deleteByPlanId(Long planId);
    void deleteByTransactionId(Long transactionId);

    @Modifying
    @Query("""
            delete from ContributionCompletion completion
            where completion.plan.id in (select plan.id from RecurringContribution plan where plan.portfolio.id = :portfolioId)
            """)
    void deleteForPortfolio(Long portfolioId);
}
