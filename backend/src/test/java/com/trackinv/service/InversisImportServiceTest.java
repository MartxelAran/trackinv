package com.trackinv.service;

import com.trackinv.dto.InversisImportPreview.Status;
import com.trackinv.model.*;
import com.trackinv.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static com.trackinv.service.InversisTestFile.*;

@ExtendWith(MockitoExtension.class)
class InversisImportServiceTest {
    @Mock PortfolioContext context;
    @Mock AssetRepository assets;
    @Mock InvestmentTransactionRepository transactions;
    private InversisImportService service;

    @BeforeEach void setUp() {
        when(context.id()).thenReturn(1L);
        lenient().when(context.importReference(anyString())).thenAnswer(invocation -> "scope:" + invocation.getArgument(0));
        service = new InversisImportService(new InversisFileParser(), context, assets, transactions);
    }

    @Test void previewNeverPersistsAndProposesOneAssetForSeveralPurchases() {
        var preview = service.preview(file(row("1", "SUSCRIPCION", "EUR", "1", "10", "10"), row("2", "SUSCRIPCION", "EUR", "2", "10", "20")));
        assertThat(preview.readyRows()).isEqualTo(2);
        assertThat(preview.newAssets()).isEqualTo(1);
        verify(assets, never()).save(any()); verify(transactions, never()).saveAllAndFlush(any());
    }

    @Test void createsMyInvestorFundAndPreservesNetAmountAndSettlementDate() {
        var portfolio = new Portfolio(); when(context.portfolio()).thenReturn(portfolio);
        var result = service.importMovements(purchase("op-1", "49.80"), List.of(), true);
        assertThat(result.importedRows()).isEqualTo(1); assertThat(result.createdAssets()).isEqualTo(1);
        var assetCaptor = ArgumentCaptor.forClass(Asset.class); verify(assets).save(assetCaptor.capture());
        assertThat(assetCaptor.getValue().getPlatform()).isEqualTo("MyInvestor");
        assertThat(assetCaptor.getValue().getPortfolio()).isSameAs(portfolio);
        var saved = captureSaved().getFirst();
        assertThat(saved.getTotalAmount()).isEqualByComparingTo("49.80");
        assertThat(saved.getUnitPrice()).isEqualByComparingTo("13.066");
        assertThat(saved.getTime()).hasToString("00:00");
        assertThat(saved.getNotes()).contains("2026-11-06", "sin desglose", "diferencia revisada -0.11 EUR");
        assertThat(saved.isTotalAmountEstimated()).isFalse(); assertThat(saved.isDateIsOrderDate()).isFalse();
    }

    @Test void exactReimportUsesOperationIdAndDoesNotSaveAgain() {
        var prior = existing(true);
        when(assets.findAllByPortfolioId(1L)).thenReturn(List.of(prior.getAsset()));
        when(transactions.findAllWithAssetByPortfolioId(1L)).thenReturn(List.of(prior));
        assertThat(service.preview(purchase("op-1", "49.91")).rows().getFirst().status()).isEqualTo(Status.ALREADY_IMPORTED);
        assertThat(service.importMovements(purchase("op-1", "49.91"), List.of("op-1"), false).importedRows()).isZero();
        verify(transactions, never()).saveAllAndFlush(any());
    }

    @Test void sameOperationIdWithChangedAmountIsNotOverwritten() {
        var prior = existing(true);
        when(assets.findAllByPortfolioId(1L)).thenReturn(List.of(prior.getAsset()));
        when(transactions.findAllWithAssetByPortfolioId(1L)).thenReturn(List.of(prior));
        assertThat(service.preview(purchase("op-1", "49.80")).rows().getFirst().status()).isEqualTo(Status.ERROR);
        assertThat(prior.getTotalAmount()).isEqualByComparingTo("49.91");
    }

    @Test void estimatedOrderIsPossibleDuplicateAndRequiresExplicitDistinctPurchaseConfirmation() {
        var prior = existing(false); prior.setDate(LocalDate.of(2026, 11, 2)); prior.setTotalAmountEstimated(true); prior.setDateIsOrderDate(true);
        when(assets.findAllByPortfolioId(1L)).thenReturn(List.of(prior.getAsset()));
        when(transactions.findAllWithAssetByPortfolioId(1L)).thenReturn(List.of(prior));
        var preview = service.preview(purchase("op-1", "49.91"));
        assertThat(preview.possibleDuplicateRows()).isEqualTo(1);
        assertThat(preview.rows().getFirst().matches().getFirst().estimated()).isTrue();
        assertThat(service.importMovements(purchase("op-1", "49.91"), List.of(), false).importedRows()).isZero();
        assertThat(service.importMovements(purchase("op-1", "49.91"), List.of("op-1"), false).importedRows()).isEqualTo(1);
        assertThat(prior.isTotalAmountEstimated()).isTrue();
        verify(assets, never()).save(any());
    }

    @Test void repeatedRowsImportOnceAndConflictingOperationIdsImportNeither() {
        var same = row("op-1", "SUSCRIPCION", "EUR", "1", "10", "10");
        assertThat(service.preview(file(same, same)).alreadyImportedRows()).isEqualTo(1);
        var changed = row("op-1", "SUSCRIPCION", "EUR", "1", "10", "11");
        var preview = service.preview(file(same, changed));
        assertThat(preview.invalidRows()).isEqualTo(2); assertThat(preview.readyRows()).isZero();
    }

    @Test void ambiguousOrMismatchedAssetsDoNotCreateAnotherAssetSilently() {
        var first = existing(false).getAsset(); var second = existing(false).getAsset();
        when(assets.findAllByPortfolioId(1L)).thenReturn(List.of(first, second));
        assertThat(service.preview(purchase("op-1", "49.91")).invalidRows()).isEqualTo(1);
        when(assets.findAllByPortfolioId(1L)).thenReturn(List.of(first)); first.setCurrency("USD");
        assertThat(service.preview(purchase("op-1", "49.91")).invalidRows()).isEqualTo(1);
    }

    @Test void concurrentUniqueReferenceConflictReturnsRetryError() {
        when(transactions.saveAllAndFlush(any())).thenThrow(new DataIntegrityViolationException("duplicate"));
        assertThatThrownBy(() -> service.importMovements(purchase("op-1", "49.91"), List.of(), false))
                .isInstanceOfSatisfying(ResponseStatusException.class, error -> assertThat(error.getStatusCode().value()).isEqualTo(409));
    }

    @Test void discrepanciesNeedConfirmationBeforeAnyWrite() {
        assertThatThrownBy(() -> service.importMovements(purchase("op-1", "49.80"), List.of(), false))
                .isInstanceOfSatisfying(ResponseStatusException.class, error -> assertThat(error.getStatusCode().value()).isEqualTo(400));
        verify(assets, never()).save(any());
        verify(transactions, never()).saveAllAndFlush(any());
    }

    @Test void confirmationAppliesOnlyToSelectedRowsAndDoesNotConfirmDuplicates() {
        var prior = existing(false);
        when(assets.findAllByPortfolioId(1L)).thenReturn(List.of(prior.getAsset()));
        when(transactions.findAllWithAssetByPortfolioId(1L)).thenReturn(List.of(prior));
        // A possible duplicate with a discrepancy is excluded; the other purchase has no discrepancy.
        var file = file(row("op-duplicate", "SUSCRIPCION", "EUR", "3.82", "13.066", "49.80"),
                row("op-new", "SUSCRIPCION", "EUR", "1", "10", "10"));
        assertThat(service.importMovements(file, List.of(), false).importedRows()).isEqualTo(1);
        assertThat(service.importMovements(purchase("op-1", "49.80"), List.of(), true).importedRows()).isZero();
    }

    @Test void previewReportsExactSignedDifferencesAsStrings() {
        var rows = service.preview(file(row("plus", "SUSCRIPCION", "EUR", "3.65", "13.6656", "50.00"),
                row("minus", "SUSCRIPCION", "EUR", "3.65", "13.6656", "49.75"),
                row("equal", "SUSCRIPCION", "EUR", "3.65", "13.6656", "49.88"))).rows();
        assertThat(rows.get(0).calculatedAmount()).isEqualTo("49.88");
        assertThat(rows.get(0).difference()).isEqualTo("0.12");
        assertThat(rows.get(1).difference()).isEqualTo("-0.13");
        assertThat(rows.get(2).difference()).isEqualTo("0.00");
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private List<InvestmentTransaction> captureSaved() {
        ArgumentCaptor<List<InvestmentTransaction>> captor = ArgumentCaptor.forClass((Class) List.class);
        verify(transactions).saveAllAndFlush(captor.capture()); return captor.getValue();
    }

    private InvestmentTransaction existing(boolean sameReference) {
        Asset asset = new Asset(); ReflectionTestUtils.setField(asset, "id", 10L);
        asset.setIdentifier(ISIN); asset.setName("Existing fund"); asset.setPlatform("MyInvestor"); asset.setCurrency("EUR"); asset.setAssetType(AssetType.FUND);
        InvestmentTransaction tx = new InvestmentTransaction(); ReflectionTestUtils.setField(tx, "id", 20L);
        tx.setAsset(asset); tx.setType(TransactionType.BUY); tx.setDate(LocalDate.of(2026, 11, 4));
        tx.setQuantity(new BigDecimal("3.82")); tx.setUnitPrice(new BigDecimal("13.066")); tx.setTotalAmount(new BigDecimal("49.91"));
        tx.setImportReference(sameReference ? "scope:inversis:myinvestor:op-1" : "old-myinvestor-reference");
        return tx;
    }
}
