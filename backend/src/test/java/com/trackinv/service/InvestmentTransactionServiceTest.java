package com.trackinv.service;

import com.trackinv.dto.TransactionRequest;
import com.trackinv.model.Asset;
import com.trackinv.model.InvestmentTransaction;
import com.trackinv.model.TransactionType;
import com.trackinv.repository.AssetRepository;
import com.trackinv.repository.InvestmentTransactionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class InvestmentTransactionServiceTest {
    @Mock private InvestmentTransactionRepository transactions;
    @Mock private AssetRepository assets;
    @Mock private PortfolioContext portfolioContext;
    private InvestmentTransactionService service;
    private Asset asset;

    @BeforeEach
    void setUp() {
        service = new InvestmentTransactionService(transactions, assets, portfolioContext,
                org.mockito.Mockito.mock(com.trackinv.repository.ContributionCompletionRepository.class));
        when(portfolioContext.id()).thenReturn(100L);
        asset = asset(1L);
    }

    @Test
    void cannotDeletePurchaseRequiredByLaterSale() {
        InvestmentTransaction buy = trade(1L, TransactionType.BUY, "10", 1);
        InvestmentTransaction sell = trade(2L, TransactionType.SELL, "6", 2);
        when(transactions.findByIdAndAssetPortfolioId(1L, 100L)).thenReturn(Optional.of(buy));
        history(buy, sell);

        assertBadRequest(() -> service.delete(1L));
        verify(transactions, never()).delete(any());
    }

    @Test
    void canDeleteSale() {
        InvestmentTransaction buy = trade(1L, TransactionType.BUY, "10", 1);
        InvestmentTransaction sell = trade(2L, TransactionType.SELL, "6", 2);
        when(transactions.findByIdAndAssetPortfolioId(2L, 100L)).thenReturn(Optional.of(sell));
        history(buy, sell);

        service.delete(2L);

        verify(transactions).delete(sell);
    }

    @Test
    void canDeletePurchaseWhenRemainingPurchasesCoverSales() {
        InvestmentTransaction first = trade(1L, TransactionType.BUY, "10", 1);
        InvestmentTransaction second = trade(2L, TransactionType.BUY, "10", 2);
        InvestmentTransaction sell = trade(3L, TransactionType.SELL, "6", 3);
        when(transactions.findByIdAndAssetPortfolioId(1L, 100L)).thenReturn(Optional.of(first));
        history(first, second, sell);

        service.delete(1L);

        verify(transactions).delete(first);
    }

    @Test
    void cannotReducePurchaseBelowSubsequentSaleAndDoesNotMutateEntity() {
        InvestmentTransaction buy = trade(1L, TransactionType.BUY, "10", 1);
        when(transactions.findByIdAndAssetPortfolioId(1L, 100L)).thenReturn(Optional.of(buy));
        when(assets.findByIdAndPortfolioId(1L, 100L)).thenReturn(Optional.of(asset));
        history(buy, trade(2L, TransactionType.SELL, "6", 2));

        assertBadRequest(() -> service.update(1L, request(1L, TransactionType.BUY, "5", 1)));

        assertThat(buy.getQuantity()).isEqualByComparingTo("10");
        verify(transactions, never()).save(any());
    }

    @Test
    void cannotMovePurchaseIfOriginalAssetWouldBeOversold() {
        InvestmentTransaction buy = trade(1L, TransactionType.BUY, "10", 1);
        when(transactions.findByIdAndAssetPortfolioId(1L, 100L)).thenReturn(Optional.of(buy));
        when(assets.findByIdAndPortfolioId(2L, 100L)).thenReturn(Optional.of(asset(2L)));
        history(buy, trade(2L, TransactionType.SELL, "6", 2));

        assertBadRequest(() -> service.update(1L, request(2L, TransactionType.BUY, "10", 1)));

        assertThat(buy.getAsset()).isSameAs(asset);
        verify(transactions, never()).save(any());
    }

    @Test
    void movingSaleAlsoValidatesDestinationPosition() {
        InvestmentTransaction sell = trade(2L, TransactionType.SELL, "6", 2);
        when(transactions.findByIdAndAssetPortfolioId(2L, 100L)).thenReturn(Optional.of(sell));
        when(assets.findByIdAndPortfolioId(2L, 100L)).thenReturn(Optional.of(asset(2L)));
        history(trade(1L, TransactionType.BUY, "10", 1), sell);
        when(transactions.findByAssetIdOrderByDateAscTimeAscIdAsc(2L)).thenReturn(List.of());

        assertBadRequest(() -> service.update(2L, request(2L, TransactionType.SELL, "6", 2)));

        assertThat(sell.getAsset()).isSameAs(asset);
    }

    @Test
    void editingPurchasePreservesIdOrderForTradesAtSameTime() {
        InvestmentTransaction buy = trade(1L, TransactionType.BUY, "10", 1);
        history(buy, trade(2L, TransactionType.SELL, "6", 1));
        when(transactions.findByIdAndAssetPortfolioId(1L, 100L)).thenReturn(Optional.of(buy));
        when(assets.findByIdAndPortfolioId(1L, 100L)).thenReturn(Optional.of(asset));
        when(transactions.save(buy)).thenReturn(buy);

        assertThat(service.update(1L, request(1L, TransactionType.BUY, "8", 1)).quantity())
                .isEqualByComparingTo("8");
    }

    @Test
    void laterPurchaseCannotCoverEarlierSale() {
        when(assets.findByIdAndPortfolioId(1L, 100L)).thenReturn(Optional.of(asset));
        history(trade(1L, TransactionType.BUY, "10", 3));

        assertBadRequest(() -> service.create(request(1L, TransactionType.SELL, "6", 2)));
        verify(transactions, never()).save(any());
    }

    @Test
    void missingImportedQuantityRejectsSaleWithValidationError() {
        InvestmentTransaction imported = trade(1L, TransactionType.BUY, "10", 1);
        imported.setQuantity(null);
        history(imported);
        when(assets.findByIdAndPortfolioId(1L, 100L)).thenReturn(Optional.of(asset));

        assertBadRequest(() -> service.create(request(1L, TransactionType.SELL, "1", 2)));
    }

    @Test
    void partialSaleCalculatesNetProceedsWithFeesAndTaxes() {
        history(trade(1L, TransactionType.BUY, "10", 1));
        when(assets.findByIdAndPortfolioId(1L, 100L)).thenReturn(Optional.of(asset));
        when(transactions.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        TransactionRequest request = new TransactionRequest(1L, TransactionType.SELL,
                LocalDate.of(2026, 1, 2), LocalTime.NOON, new BigDecimal("2.5"),
                new BigDecimal("10.125"), new BigDecimal("0.30"), new BigDecimal("0.20"), null, null);

        assertThat(service.create(request).totalAmount()).isEqualByComparingTo("24.81");
    }

    @Test
    void dividendCannotHaveNegativeOrZeroNetAmount() {
        when(assets.findByIdAndPortfolioId(1L, 100L)).thenReturn(Optional.of(asset));
        for (String tax : List.of("9", "10")) {
            TransactionRequest request = new TransactionRequest(1L, TransactionType.DIVIDEND,
                    LocalDate.of(2026, 1, 1), LocalTime.NOON, null, null,
                    BigDecimal.ONE, new BigDecimal(tax), BigDecimal.TEN, null);
            assertBadRequest(() -> service.create(request));
        }
        verify(transactions, never()).save(any());
    }

    @Test
    void previewCalculatesPurchaseWithoutPersisting() {
        when(assets.findByIdAndPortfolioId(1L, 100L)).thenReturn(Optional.of(asset));
        history();
        TransactionRequest request = new TransactionRequest(1L, TransactionType.BUY,
                LocalDate.of(2026, 1, 1), LocalTime.NOON, new BigDecimal("2.5"),
                new BigDecimal("10.125"), new BigDecimal("0.30"), new BigDecimal("0.20"), null, " reference ");

        var result = service.preview(request);

        assertThat(result.id()).isNull();
        assertThat(result.totalAmount()).isEqualByComparingTo("25.81");
        assertThat(result.notes()).isEqualTo("reference");
        assertThat(result.totalAmountEstimated()).isFalse();
        verify(transactions, never()).save(any());
    }

    @Test
    void previewRejectsSaleWithoutAvailableUnits() {
        when(assets.findByIdAndPortfolioId(1L, 100L)).thenReturn(Optional.of(asset));
        history();

        assertBadRequest(() -> service.preview(request(1L, TransactionType.SELL, "1", 1)));

        verify(transactions, never()).save(any());
    }

    @Test
    void confirmationRevalidatesPositionAfterSuccessfulPreview() {
        when(assets.findByIdAndPortfolioId(1L, 100L)).thenReturn(Optional.of(asset));
        InvestmentTransaction buy = trade(1L, TransactionType.BUY, "10", 1);
        when(transactions.findByAssetIdOrderByDateAscTimeAscIdAsc(1L))
                .thenReturn(List.of(buy))
                .thenReturn(List.of(buy, trade(2L, TransactionType.SELL, "8", 2)));
        TransactionRequest request = request(1L, TransactionType.SELL, "5", 3);

        assertThat(service.preview(request).quantity()).isEqualByComparingTo("5");
        assertBadRequest(() -> service.create(request));

        verify(transactions, never()).save(any());
    }

    @Test
    void dividendPreviewSeparatesFeesAndTaxes() {
        when(assets.findByIdAndPortfolioId(1L, 100L)).thenReturn(Optional.of(asset));
        history();
        var result = service.preview(new TransactionRequest(1L, TransactionType.DIVIDEND,
                LocalDate.of(2026, 1, 1), LocalTime.NOON, null, null,
                new BigDecimal("1.50"), new BigDecimal("19"), new BigDecimal("100"), null));

        assertThat(result.totalAmount()).isEqualByComparingTo("79.50");
        assertThat(result.fees()).isEqualByComparingTo("1.50");
        assertThat(result.taxes()).isEqualByComparingTo("19");
        assertThat(result.quantity()).isNull();
        verify(transactions, never()).save(any());
    }

    @Test
    void feePreviewHasNoQuantityAndDoesNotPersist() {
        when(assets.findByIdAndPortfolioId(1L, 100L)).thenReturn(Optional.of(asset));
        history();
        var result = service.preview(new TransactionRequest(1L, TransactionType.FEE,
                LocalDate.of(2026, 1, 1), LocalTime.NOON, null, null,
                null, null, new BigDecimal("3.25"), null));

        assertThat(result.totalAmount()).isEqualByComparingTo("3.25");
        assertThat(result.fees()).isEqualByComparingTo("3.25");
        assertThat(result.quantity()).isNull();
        verify(transactions, never()).save(any());
    }

    @Test
    void purchaseFromTotalSpentSubtractsCostsBeforeCalculatingUnits() {
        when(assets.findByIdAndPortfolioId(1L, 100L)).thenReturn(Optional.of(asset));
        history();
        var result = service.preview(amountPurchase("103", "10", "1", "2"));

        assertThat(result.quantity()).isEqualByComparingTo("10");
        assertThat(result.totalAmount()).isEqualByComparingTo("103");
        assertThat(result.fees()).isEqualByComparingTo("1");
        assertThat(result.taxes()).isEqualByComparingTo("2");
        verify(transactions, never()).save(any());
    }

    @Test
    void purchaseFromTotalSpentRoundsUnitsAndPreservesOriginalAmount() {
        when(assets.findByIdAndPortfolioId(1L, 100L)).thenReturn(Optional.of(asset));
        history();
        when(transactions.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        var result = service.create(amountPurchase("100", "3", null, null));

        assertThat(result.quantity()).isEqualByComparingTo("33.33333333");
        assertThat(result.totalAmount()).isEqualByComparingTo("100.00");
        assertThat(result.totalAmountEstimated()).isFalse();
    }

    @Test
    void cannotProvideBothUnitsAndTotalSpent() {
        when(assets.findByIdAndPortfolioId(1L, 100L)).thenReturn(Optional.of(asset));
        assertBadRequest(() -> service.preview(new TransactionRequest(1L, TransactionType.BUY,
                LocalDate.of(2026, 1, 1), LocalTime.NOON, BigDecimal.TEN, BigDecimal.TEN,
                null, null, new BigDecimal("100"), null)));
        verify(transactions, never()).save(any());
    }

    @Test
    void spentMustCoverFeesAndTaxes() {
        when(assets.findByIdAndPortfolioId(1L, 100L)).thenReturn(Optional.of(asset));
        assertBadRequest(() -> service.preview(amountPurchase("3", "10", "1", "2")));
        assertBadRequest(() -> service.preview(amountPurchase("2", "10", "1", "2")));
    }

    @Test
    void amountModeStillRequiresAnExecutedPrice() {
        when(assets.findByIdAndPortfolioId(1L, 100L)).thenReturn(Optional.of(asset));
        assertBadRequest(() -> service.preview(amountPurchase("100", null, null, null)));
        assertBadRequest(() -> service.preview(amountPurchase("100", "0", null, null)));
    }

    @Test
    void rejectsUnrepresentableUnitsInsteadOfSilentlyChangingSpentAmount() {
        when(assets.findByIdAndPortfolioId(1L, 100L)).thenReturn(Optional.of(asset));
        assertBadRequest(() -> service.preview(amountPurchase("0.01", "10000000000", null, null)));
        assertBadRequest(() -> service.preview(amountPurchase("151", "10000000000", null, null)));
        assertBadRequest(() -> service.preview(amountPurchase("999999999999999999.99", "0.00000001", null, null)));
    }

    @Test
    void totalSpentModeIsNotAcceptedForSales() {
        when(assets.findByIdAndPortfolioId(1L, 100L)).thenReturn(Optional.of(asset));
        assertBadRequest(() -> service.preview(new TransactionRequest(1L, TransactionType.SELL,
                LocalDate.of(2026, 1, 1), LocalTime.NOON, BigDecimal.ONE, BigDecimal.TEN,
                null, null, BigDecimal.TEN, null)));
    }

    private TransactionRequest amountPurchase(String amount, String price, String fees, String taxes) {
        return new TransactionRequest(1L, TransactionType.BUY, LocalDate.of(2026, 1, 1), LocalTime.NOON,
                null, price == null ? null : new BigDecimal(price), fees == null ? null : new BigDecimal(fees),
                taxes == null ? null : new BigDecimal(taxes), new BigDecimal(amount), null);
    }

    private void history(InvestmentTransaction... entries) {
        when(transactions.findByAssetIdOrderByDateAscTimeAscIdAsc(1L)).thenReturn(List.of(entries));
    }

    private Asset asset(Long id) {
        Asset result = new Asset();
        ReflectionTestUtils.setField(result, "id", id);
        result.setName("Test asset");
        return result;
    }

    private InvestmentTransaction trade(Long id, TransactionType type, String quantity, int day) {
        InvestmentTransaction result = new InvestmentTransaction();
        ReflectionTestUtils.setField(result, "id", id);
        result.setAsset(asset);
        result.setType(type);
        result.setDate(LocalDate.of(2026, 1, day));
        result.setTime(LocalTime.NOON);
        result.setQuantity(new BigDecimal(quantity));
        result.setUnitPrice(BigDecimal.TEN);
        result.setTotalAmount(result.getQuantity().multiply(BigDecimal.TEN));
        return result;
    }

    private TransactionRequest request(Long assetId, TransactionType type, String quantity, int day) {
        return new TransactionRequest(assetId, type, LocalDate.of(2026, 1, day), LocalTime.NOON,
                new BigDecimal(quantity), BigDecimal.TEN, null, null, null, null);
    }

    private void assertBadRequest(Runnable operation) {
        assertThatThrownBy(operation::run).isInstanceOfSatisfying(ResponseStatusException.class,
                exception -> assertThat(exception.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST));
    }
}
