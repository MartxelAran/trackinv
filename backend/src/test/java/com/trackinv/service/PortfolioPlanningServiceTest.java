package com.trackinv.service;

import com.trackinv.dto.*;
import com.trackinv.dto.PortfolioAnalysisResponse.PositionAnalysis;
import com.trackinv.model.*;
import com.trackinv.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.List;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class PortfolioPlanningServiceTest {
    private final PortfolioContext context = mock(PortfolioContext.class);
    private final PortfolioRepository portfolios = mock(PortfolioRepository.class);
    private final AssetRepository assets = mock(AssetRepository.class);
    private final PortfolioSummaryService summaries = mock(PortfolioSummaryService.class);
    private final PortfolioAnalysisService analysis = mock(PortfolioAnalysisService.class);
    private final PortfolioPlanningService service = new PortfolioPlanningService(context, portfolios, assets, summaries, analysis);
    private Portfolio portfolio;
    private Asset first;
    private Asset second;

    @BeforeEach void setUp() {
        portfolio = new Portfolio(); portfolio.setGoalCurrency("EUR");
        when(context.portfolio()).thenReturn(portfolio); when(context.id()).thenReturn(10L);
        first = asset(1L, "EUR", "50"); second = asset(2L, "EUR", "50");
        when(assets.findAllByPortfolioId(10L)).thenReturn(List.of(first, second));
        when(summaries.getSummary()).thenReturn(new PortfolioSummaryResponse(List.of(), List.of()));
        positions(position(1L, "EUR", "80.00"), position(2L, "EUR", "20.00"));
    }

    private BigDecimal decimal(String value) { return new BigDecimal(value); }
    private Asset asset(Long id, String currency, String weight) {
        Asset asset = new Asset(); ReflectionTestUtils.setField(asset, "id", id);
        asset.setName("Activo " + id); asset.setPlatform("Broker"); asset.setCurrency(currency);
        asset.setTargetWeight(weight == null ? null : decimal(weight)); return asset;
    }
    private PositionAnalysis position(Long id, String currency, String value) {
        return position(id, currency, value, true, true, LocalDate.now());
    }
    private PositionAnalysis position(Long id, String currency, String value, boolean valued, boolean complete, LocalDate date) {
        return new PositionAnalysis(id, "Activo " + id, "FUND", "Broker", currency, BigDecimal.ONE,
                decimal(value), decimal(value), BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO, valued, false, complete, date, List.of());
    }
    private void positions(PositionAnalysis... rows) {
        when(analysis.getAnalysis()).thenReturn(new PortfolioAnalysisResponse(List.of(), List.of(rows), List.of(), List.of()));
    }
    private AllocationRequest allocation(AllocationRequest.Weight... weights) { return new AllocationRequest("EUR", List.of(weights)); }
    private AllocationRequest.Weight weight(Long id, String value) { return new AllocationRequest.Weight(id, decimal(value)); }

    @Test void goalUsesNetRecordedCapitalAndKeepsCurrenciesSeparate() {
        portfolio.setGoalAmount(decimal("1000")); portfolio.setGoalDate(LocalDate.now().plusMonths(3));
        when(summaries.getSummary()).thenReturn(new PortfolioSummaryResponse(List.of(
                new PortfolioPositionResponse(1L, "Euro", "Broker", "EUR", BigDecimal.ONE, decimal("300"), decimal("50"), decimal("250"), true, false),
                new PortfolioPositionResponse(2L, "Dollar", "Broker", "USD", BigDecimal.ONE, decimal("9000"), BigDecimal.ZERO, decimal("9000"), true, true)), List.of()));
        var goal = service.getPlan().goal();
        assertThat(goal.netInvested()).isEqualByComparingTo("250");
        assertThat(goal.remaining()).isEqualByComparingTo("750");
        assertThat(goal.progressPercent()).isEqualByComparingTo("25");
        long months = ChronoUnit.MONTHS.between(YearMonth.now(), YearMonth.from(portfolio.getGoalDate())) + 1;
        assertThat(goal.contributionMonths()).isEqualTo(months);
        assertThat(goal.monthlyContribution().multiply(BigDecimal.valueOf(months))).isGreaterThanOrEqualTo(decimal("750"));
        assertThat(goal.estimatedTransactions()).isFalse();
    }

    @Test void overdueGoalDoesNotInventMonthlySchedule() {
        portfolio.setGoalAmount(decimal("100")); portfolio.setGoalDate(LocalDate.now().minusDays(1));
        var goal = service.getPlan().goal();
        assertThat(goal.overdue()).isTrue(); assertThat(goal.monthlyContribution()).isNull();
    }

    @Test void reachedGoalHasNoRemainingContributionEvenAfterDeadline() {
        portfolio.setGoalAmount(decimal("1000")); portfolio.setGoalDate(LocalDate.now().minusDays(1));
        when(summaries.getSummary()).thenReturn(new PortfolioSummaryResponse(List.of(
                new PortfolioPositionResponse(1L, "Euro", "Broker", "EUR", BigDecimal.ONE,
                        decimal("1200"), BigDecimal.ZERO, decimal("1200"), true, false)), List.of()));
        var goal = service.getPlan().goal();
        assertThat(goal.remaining()).isZero(); assertThat(goal.monthlyContribution()).isZero();
        assertThat(goal.overdue()).isFalse(); assertThat(goal.progressPercent()).isEqualByComparingTo("120");
    }

    @Test void goalCanBeRemovedWithoutModifyingInvestments() {
        portfolio.setGoalAmount(decimal("100")); portfolio.setGoalDate(LocalDate.now());
        service.saveGoal(new PortfolioGoalRequest(null, null, "EUR"));
        assertThat(portfolio.getGoalAmount()).isNull(); assertThat(portfolio.getGoalDate()).isNull();
        verifyNoInteractions(assets);
    }

    @Test void goalRequiresBothAmountAndDate() {
        assertThatThrownBy(() -> service.saveGoal(new PortfolioGoalRequest(decimal("100"), null, "EUR")))
                .isInstanceOf(ResponseStatusException.class);
        verify(portfolios, never()).save(any());
    }

    @Test void targetWeightsMustSumExactlyOneHundredBeforeAnyChanges() {
        assertThatThrownBy(() -> service.saveAllocation(allocation(weight(1L, "49.99"), weight(2L, "50"))))
                .isInstanceOf(ResponseStatusException.class);
        assertThat(first.getTargetWeight()).isEqualByComparingTo("50"); verify(assets, never()).saveAll(any());
    }

    @Test void targetsCannotContainForeignAssetsOrDuplicateIds() {
        assertThatThrownBy(() -> service.saveAllocation(allocation(weight(99L, "100")))).isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() -> service.saveAllocation(allocation(weight(1L, "50"), weight(1L, "50"))))
                .isInstanceOf(ResponseStatusException.class);
        verify(assets, never()).saveAll(any());
    }

    @Test void savingAndRemovingAllocationPreservesOtherCurrencies() {
        second.setCurrency("USD"); second.setTargetWeight(decimal("100"));
        service.saveAllocation(allocation(weight(1L, "100")));
        assertThat(first.getTargetWeight()).isEqualByComparingTo("100");
        assertThat(second.getTargetWeight()).isEqualByComparingTo("100");
        service.saveAllocation(allocation());
        assertThat(first.getTargetWeight()).isNull(); assertThat(second.getTargetWeight()).isEqualByComparingTo("100");
    }

    @Test void allocationCannotCombineDifferentCurrencies() {
        second.setCurrency("USD");
        assertThatThrownBy(() -> service.saveAllocation(allocation(weight(1L, "50"), weight(2L, "50"))))
                .isInstanceOf(ResponseStatusException.class);
    }

    @Test void rebalanceUsesTheEntireCurrencyValueIncludingZeroTargetPositions() {
        first.setTargetWeight(decimal("0")); second.setTargetWeight(decimal("100"));
        var allocation = service.getPlan().allocations().getFirst();
        assertThat(allocation.ready()).isTrue(); assertThat(allocation.totalValue()).isEqualByComparingTo("100");
        assertThat(allocation.rows().getFirst().adjustment()).isEqualByComparingTo("-80");
        assertThat(allocation.rows().getLast().adjustment()).isEqualByComparingTo("80");
        assertThat(allocation.rows().getFirst().deviationPoints()).isEqualByComparingTo("80");
    }

    @Test void missingValuationBlocksAllAdjustmentsRatherThanUsingPartialTotals() {
        positions(position(1L, "EUR", "80.00"), position(2L, "EUR", "0.00", false, true, null));
        var result = service.getPlan(); var allocation = result.allocations().getFirst();
        assertThat(allocation.ready()).isFalse(); assertThat(allocation.totalValue()).isNull();
        assertThat(allocation.rows()).allSatisfy(row -> { assertThat(row.adjustment()).isNull(); assertThat(row.currentPercent()).isNull(); });
        assertThat(result.goal().estimatedMarketValue()).isNull();
    }

    @Test void incompleteQuantitiesBlockAdjustments() {
        positions(position(1L, "EUR", "80.00"), position(2L, "EUR", "20.00", true, false, LocalDate.now()));
        assertThat(service.getPlan().allocations().getFirst().ready()).isFalse();
    }

    @Test void staleOrFuturePricesBlockAdjustmentsAndGoalMarketValue() {
        for (LocalDate date : List.of(LocalDate.now().minusDays(8), LocalDate.now().plusDays(1))) {
            positions(position(1L, "EUR", "80.00"), position(2L, "EUR", "20.00", true, true, date));
            var result = service.getPlan();
            assertThat(result.allocations().getFirst().ready()).isFalse();
            assertThat(result.goal().estimatedMarketValue()).isNull();
        }
    }

    @Test void centRoundingKeepsTargetsNonnegativeAndAdjustmentsBalanced() {
        Asset third = asset(3L, "EUR", "33.34");
        first.setTargetWeight(decimal("33.33")); second.setTargetWeight(decimal("33.33"));
        when(assets.findAllByPortfolioId(10L)).thenReturn(List.of(first, second, third));
        positions(position(1L, "EUR", "0.01"), position(2L, "EUR", "0.01"), position(3L, "EUR", "0.00"));
        var rows = service.getPlan().allocations().getFirst().rows();
        assertThat(rows).allSatisfy(row -> assertThat(row.targetValue()).isNotNegative());
        assertThat(rows.stream().map(PortfolioPlanResponse.Row::targetValue).reduce(BigDecimal.ZERO, BigDecimal::add))
                .isEqualByComparingTo("0.02");
        assertThat(rows.stream().map(PortfolioPlanResponse.Row::adjustment).reduce(BigDecimal.ZERO, BigDecimal::add)).isZero();
    }

    @Test void changedAssetSetInvalidatesSavedAllocation() {
        when(assets.findAllByPortfolioId(10L)).thenReturn(List.of(first));
        positions(position(1L, "EUR", "80.00"));
        var allocation = service.getPlan().allocations().getFirst();
        assertThat(allocation.ready()).isFalse(); assertThat(allocation.warnings()).anyMatch(message -> message.contains("100 %"));
    }

    @Test void currenciesAreRebalancedIndependently() {
        first.setTargetWeight(decimal("100")); second.setTargetWeight(decimal("100")); second.setCurrency("USD");
        positions(position(1L, "EUR", "80.00"), position(2L, "USD", "20.00"));
        assertThat(service.getPlan().allocations()).hasSize(2).allSatisfy(allocation -> {
            assertThat(allocation.ready()).isTrue(); assertThat(allocation.rows()).singleElement()
                    .satisfies(row -> assertThat(row.adjustment()).isZero());
        });
    }
}
