package com.trackinv.service;

import com.trackinv.model.*;
import com.trackinv.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class ContributionServiceTest {
    private final PortfolioContext context = mock(PortfolioContext.class);
    private final RecurringContributionRepository plans = mock(RecurringContributionRepository.class);
    private final ContributionCompletionRepository completions = mock(ContributionCompletionRepository.class);
    private final InvestmentTransactionRepository transactions = mock(InvestmentTransactionRepository.class);
    private final ContributionService service = new ContributionService(context, plans, completions, transactions,
            mock(AssetRepository.class), mock(InvestmentTransactionService.class));
    private RecurringContribution plan;
    private InvestmentTransaction buy;
    private final YearMonth month = YearMonth.now().minusMonths(1);
    @BeforeEach void setUp() {
        when(context.id()).thenReturn(10L);
        plan = new RecurringContribution(); ReflectionTestUtils.setField(plan, "id", 1L);
        plan.setName("Ahorro"); plan.setAmount(new BigDecimal("200")); plan.setCurrency("EUR"); plan.setStartDate(LocalDate.of(2024, 1, 31));
        when(plans.findByIdAndPortfolioId(1L, 10L)).thenReturn(Optional.of(plan));
        when(plans.findByPortfolioIdOrderByIdAsc(10L)).thenReturn(List.of(plan));
        buy = new InvestmentTransaction(); ReflectionTestUtils.setField(buy, "id", 20L);
        Asset asset = new Asset(); asset.setCurrency("EUR"); buy.setAsset(asset); buy.setType(TransactionType.BUY);
        buy.setDate(month.atDay(1)); buy.setTotalAmount(new BigDecimal("200"));
        when(transactions.findByIdAndAssetPortfolioId(20L, 10L)).thenReturn(Optional.of(buy));
    }
    @Test void day31ClampsForFebruaryWithoutDriftingInMarch() {
        assertThat(ContributionService.dueDate(plan, YearMonth.of(2024, 2))).isEqualTo(LocalDate.of(2024, 2, 29));
        assertThat(ContributionService.dueDate(plan, YearMonth.of(2025, 2))).isEqualTo(LocalDate.of(2025, 2, 28));
        assertThat(ContributionService.dueDate(plan, YearMonth.of(2025, 3))).isEqualTo(LocalDate.of(2025, 3, 31));
    }
    @Test void periodsOutsidePlanDoNotProducePendingContributions() {
        assertThat(ContributionService.dueDate(plan, YearMonth.of(2023, 12))).isNull();
        plan.setEndDate(LocalDate.of(2024, 2, 28));
        assertThat(ContributionService.dueDate(plan, YearMonth.of(2024, 2))).isNull();
    }
    @Test void completionOnlyLinksAnExistingBuyAndSnapshotsThePlannedAmount() {
        service.complete(1L, month.toString(), 20L, false);
        verify(completions).saveAndFlush(argThat(row -> row.getTransaction() == buy
                && row.getPlannedAmount().compareTo(new BigDecimal("200")) == 0 && row.getMonth().equals(month.atDay(1))));
        verify(transactions, never()).save(any());
    }
    @Test void differentAmountNeedsExplicitAcceptance() {
        buy.setTotalAmount(new BigDecimal("199.99"));
        assertThatThrownBy(() -> service.complete(1L, month.toString(), 20L, false)).isInstanceOf(ResponseStatusException.class);
        verify(completions, never()).saveAndFlush(any());
        service.complete(1L, month.toString(), 20L, true);
        verify(completions).saveAndFlush(any());
    }
    @Test void cannotLinkUnverifiedAmountOrOrderDate() {
        buy.setTotalAmountEstimated(true);
        assertThatThrownBy(() -> service.complete(1L, month.toString(), 20L, true)).isInstanceOf(ResponseStatusException.class);
        buy.setTotalAmountEstimated(false); buy.setDateIsOrderDate(true);
        assertThatThrownBy(() -> service.complete(1L, month.toString(), 20L, true)).isInstanceOf(ResponseStatusException.class);
        verify(completions, never()).saveAndFlush(any());
    }
    @Test void cannotLinkSalesOtherCurrenciesOrAnotherMonth() {
        buy.setType(TransactionType.SELL);
        assertThatThrownBy(() -> service.complete(1L, month.toString(), 20L, true)).isInstanceOf(ResponseStatusException.class);
        buy.setType(TransactionType.BUY); buy.getAsset().setCurrency("USD");
        assertThatThrownBy(() -> service.complete(1L, month.toString(), 20L, true)).isInstanceOf(ResponseStatusException.class);
        buy.getAsset().setCurrency("EUR"); buy.setDate(month.minusMonths(1).atDay(1));
        assertThatThrownBy(() -> service.complete(1L, month.toString(), 20L, true)).isInstanceOf(ResponseStatusException.class);
    }
    @Test void futurePurchasesCannotCompleteAnOccurrence() {
        buy.setDate(LocalDate.now().plusMonths(1));
        assertThatThrownBy(() -> service.complete(1L, YearMonth.from(buy.getDate()).toString(), 20L, true))
                .isInstanceOf(ResponseStatusException.class);
    }
    @Test void aPurchaseCannotCompleteMultiplePlans() {
        when(completions.existsByTransactionId(20L)).thenReturn(true);
        assertThatThrownBy(() -> service.complete(1L, month.toString(), 20L, false)).isInstanceOfSatisfying(ResponseStatusException.class,
                error -> assertThat(error.getStatusCode().value()).isEqualTo(409));
    }
    @Test void repeatedCompletionIsIdempotent() {
        var existing = new ContributionCompletion(); existing.setTransaction(buy);
        when(completions.findByPlanIdAndMonth(1L, month.atDay(1))).thenReturn(Optional.of(existing));
        service.complete(1L, month.toString(), 20L, false);
        verify(completions, never()).saveAndFlush(any());
    }
    @Test void ownershipIsCheckedBeforeLookingUpPurchases() {
        when(plans.findByIdAndPortfolioId(1L, 10L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.complete(1L, month.toString(), 20L, false)).isInstanceOf(ResponseStatusException.class);
        verify(transactions, never()).findByIdAndAssetPortfolioId(any(), any());
    }
    @Test void pausedPlanHasNoPendingTotalAndCannotBeCompleted() {
        plan.setActive(false);
        var response = service.list(month.toString());
        assertThat(response.plans().getFirst().status()).isEqualTo("PAUSED"); assertThat(response.totals()).isEmpty();
        assertThatThrownBy(() -> service.complete(1L, month.toString(), 20L, false)).isInstanceOf(ResponseStatusException.class);
    }
    @Test void pausedPlanKeepsCompletedHistoryAndActualAmount() {
        plan.setActive(false); buy.setTotalAmount(new BigDecimal("199.99"));
        var completion = new ContributionCompletion(); completion.setPlan(plan); completion.setTransaction(buy);
        completion.setDueDate(month.atEndOfMonth()); completion.setPlannedAmount(new BigDecimal("200"));
        when(completions.findForMonth(10L, month.atDay(1))).thenReturn(List.of(completion));
        var result = service.list(month.toString());
        assertThat(result.plans().getFirst().status()).isEqualTo("COMPLETED");
        assertThat(result.plans().getFirst().difference()).isEqualByComparingTo("-0.01");
        assertThat(result.totals().getFirst().completed()).isEqualByComparingTo("199.99");
        assertThat(result.totals().getFirst().pending()).isZero();
    }
    @Test void reminderIncludesPreviousMonthsAndSkipsCompletedOrPausedPlans() {
        plan.setStartDate(month.minusMonths(1).atDay(1));
        plan.setEndDate(month.atEndOfMonth());
        assertThat(service.reminder().count()).isEqualTo(2);
        var completion = new ContributionCompletion();
        completion.setPlan(plan);
        completion.setMonth(plan.getStartDate());
        when(completions.findByPlanPortfolioId(10L)).thenReturn(List.of(completion));
        assertThat(service.reminder().oldestDueDate()).isEqualTo(month.atDay(1));
        assertThat(service.reminder().count()).isOne();
        plan.setActive(false);
        assertThat(service.reminder().count()).isZero();
        plan.setActive(true);
        plan.setEndDate(null);
        plan.setStartDate(LocalDate.now().plusDays(1));
        assertThat(service.reminder().count()).isZero();
    }

    @Test void undoOnlyDeletesTheLink() {
        var existing = new ContributionCompletion();
        when(completions.findByPlanIdAndMonth(1L, month.atDay(1))).thenReturn(Optional.of(existing));
        service.undo(1L, month.toString()); verify(completions).delete(existing); verify(transactions, never()).delete(any());
    }
}
