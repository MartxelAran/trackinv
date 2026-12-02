package com.trackinv.service;

import com.trackinv.dto.TransactionRequest;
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

class TransactionEditingTest {
    private final InvestmentTransactionRepository transactions = mock(InvestmentTransactionRepository.class);
    private final AssetRepository assets = mock(AssetRepository.class);
    private final PortfolioContext context = mock(PortfolioContext.class);
    private final ContributionCompletionRepository completions = mock(ContributionCompletionRepository.class);
    private final InvestmentTransactionService service = new InvestmentTransactionService(transactions, assets, context, completions);
    private Asset asset;
    private InvestmentTransaction original;
    @BeforeEach void setUp() {
        asset = new Asset(); ReflectionTestUtils.setField(asset, "id", 1L); asset.setName("Fund");
        original = trade(1L, TransactionType.BUY, "10", 1);
        when(context.id()).thenReturn(10L); when(assets.findByIdAndPortfolioId(1L, 10L)).thenReturn(Optional.of(asset));
        when(transactions.findByIdAndAssetPortfolioId(1L, 10L)).thenReturn(Optional.of(original));
        when(transactions.findByAssetIdOrderByDateAscTimeAscIdAsc(1L)).thenReturn(List.of(original));
        when(transactions.save(any())).thenAnswer(call -> call.getArgument(0));
    }
    private InvestmentTransaction trade(Long id, TransactionType type, String quantity, int day) {
        var row = new InvestmentTransaction(); ReflectionTestUtils.setField(row, "id", id); row.setAsset(asset);
        row.setType(type); row.setQuantity(new BigDecimal(quantity)); row.setUnitPrice(BigDecimal.TEN);
        row.setTotalAmount(row.getQuantity().multiply(BigDecimal.TEN)); row.setDate(LocalDate.of(2026, 1, day)); return row;
    }
    private TransactionRequest request(String quantity, BigDecimal price) {
        return new TransactionRequest(1L, original.getType(), original.getDate(), LocalTime.MIDNIGHT,
                new BigDecimal(quantity), price, BigDecimal.ZERO, BigDecimal.ZERO, null, "Updated notes");
    }
    @Test void updatePreviewReplacesExistingSaleInsteadOfCountingItTwice() {
        original.setType(TransactionType.SELL); original.setQuantity(new BigDecimal("6")); original.setTotalAmount(new BigDecimal("60"));
        original.setDate(LocalDate.of(2026, 1, 2));
        var buy = trade(2L, TransactionType.BUY, "10", 1);
        when(transactions.findByAssetIdOrderByDateAscTimeAscIdAsc(1L)).thenReturn(List.of(buy, original));
        var preview = service.previewUpdate(1L, request("6", BigDecimal.TEN));
        assertThat(preview.after().quantity()).isEqualTo("6"); assertThat(preview.amountChanged()).isFalse();
        assertThat(original.getNotes()).isNull(); verify(transactions, never()).save(any()); verifyNoInteractions(completions);
    }
    @Test void metadataCorrectionPreservesReportedNetExactDecimalsFlagsAndSourceReference() {
        original.setQuantity(BigDecimal.ONE); original.setUnitPrice(new BigDecimal("123456789012.12345678"));
        original.setTotalAmount(new BigDecimal("50.12")); original.setImportReference("source-reference");
        original.setTotalAmountEstimated(true); original.setDateIsOrderDate(true);
        var input = request("1.00000000", new BigDecimal("123456789012.12345678"));
        assertThat(service.editDetails(1L).transaction().unitPrice()).isEqualTo("123456789012.12345678");
        assertThat(service.previewUpdate(1L, input).amountChanged()).isFalse();
        var updated = service.update(1L, input);
        assertThat(updated.totalAmount()).isEqualByComparingTo("50.12"); assertThat(updated.totalAmountEstimated()).isTrue();
        assertThat(updated.dateIsOrderDate()).isTrue(); assertThat(original.getImportReference()).isEqualTo("source-reference");
        verifyNoInteractions(completions);
    }
    @Test void economicCorrectionInvalidatesCompletionAndShowsExactDifference() {
        var input = request("11", BigDecimal.TEN);
        var preview = service.previewUpdate(1L, input);
        assertThat(new BigDecimal(preview.amountDifference())).isEqualByComparingTo("10");
        service.update(1L, input); verify(completions).deleteByTransactionId(1L);
        assertThat(original.getTotalAmount()).isEqualByComparingTo("110");
    }
    @Test void invalidCorrectionDoesNotUnlinkCompletionOrMutateOriginal() {
        when(transactions.findByAssetIdOrderByDateAscTimeAscIdAsc(1L)).thenReturn(List.of(original, trade(2L, TransactionType.SELL, "6", 2)));
        assertThatThrownBy(() -> service.update(1L, request("5", BigDecimal.TEN))).isInstanceOf(ResponseStatusException.class);
        assertThat(original.getQuantity()).isEqualByComparingTo("10"); verifyNoInteractions(completions);
    }
    @Test void dividendEditorReceivesGrossAmountComputedInBackend() {
        original.setType(TransactionType.DIVIDEND); original.setTotalAmount(new BigDecimal("78.01"));
        original.setFees(new BigDecimal("2.00")); original.setTaxes(new BigDecimal("20.00"));
        assertThat(service.editDetails(1L).grossAmount()).isEqualTo("100.01");
    }
}
