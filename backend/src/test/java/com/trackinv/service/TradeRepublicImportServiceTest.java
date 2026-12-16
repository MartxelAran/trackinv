package com.trackinv.service;

import com.trackinv.dto.TradeRepublicImportPreviewRow;
import com.trackinv.model.Asset;
import com.trackinv.model.AssetType;
import com.trackinv.model.InvestmentTransaction;
import com.trackinv.model.Portfolio;
import com.trackinv.model.TransactionType;
import com.trackinv.repository.AssetRepository;
import com.trackinv.repository.InvestmentTransactionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TradeRepublicImportServiceTest {

    @Mock private PortfolioContext context;
    @Mock private AssetRepository assets;
    @Mock private InvestmentTransactionRepository transactions;
    @Captor private ArgumentCaptor<List<InvestmentTransaction>> savedTransactions;
    @Captor private ArgumentCaptor<Iterable<Asset>> savedAssets;

    private TradeRepublicImportService service;

    @BeforeEach
    void setUp() {
        when(context.id()).thenReturn(7L);
        when(context.importReference(anyString())).thenAnswer(call -> "portfolio-7:" + call.getArgument(0));
        service = new TradeRepublicImportService(assets, transactions, context);
    }

    @Test
    void previewsPurchasesAcrossProductClassesAndIgnoresOtherMovements() {
        var preview = service.preview(csv(
                buy("STOCK", "TEST-STOCK", "stock-1"),
                buy("ETF", "TEST-ETF", "etf-1"),
                buy("FUND", "TEST-FUND", "fund-1"),
                buy("CRYPTO", "ETH", "crypto-1"),
                buy("BOND", "TEST-BOND", "bond-1"),
                buy("DERIVATIVE", "TEST-DERIVATIVE", "derivative-1"),
                buy("FUND", "IE00B4ND3602", "gold-1"),
                buy("CRYPTO", "BTC", "btc-1"),
                "2026-04-10T10:00:00Z,SELL,STOCK,Test,TEST-STOCK,-2,50,100,,,EUR,sell-1",
                "2026-04-10T10:00:00Z,CUSTOMER_INBOUND,,Transfer,,,,100,,,EUR,cash-1",
                "2026-04-10T10:00:00Z,BENEFITS_SAVEBACK,FUND,Test,TEST-FUND,,,1,,,EUR,saveback-1",
                "2026-04-10T10:00:00Z,MIGRATION,STOCK,Test,TEST-STOCK,2,,,,,EUR,migration-1"
        ));

        assertThat(preview.sourceRows()).isEqualTo(12);
        assertThat(preview.importableRows()).isEqualTo(8);
        assertThat(preview.rows()).extracting(TradeRepublicImportPreviewRow::assetType)
                .containsExactly(AssetType.STOCK, AssetType.ETF, AssetType.FUND, AssetType.CRYPTO,
                        AssetType.OTHER, AssetType.OTHER, AssetType.FUND, AssetType.CRYPTO);
        assertThat(preview.savebackRowsSkipped()).isEqualTo(1);
        assertThat(preview.migrationRowsSkipped()).isEqualTo(1);
        assertThat(preview.otherRowsSkipped()).isEqualTo(2);
        verify(assets).findAllByIdentifierIgnoreCaseAndPlatformIgnoreCaseAndPortfolioId("ETH", "Trade Republic", 7L);
    }

    @Test
    void savesReportedBondCostAndCreatesOneAssetForSeveralPurchases() {
        var portfolio = new Portfolio();
        when(context.portfolio()).thenReturn(portfolio);
        var result = service.importPurchases(csv(
                "2026-04-10T10:00:00Z,BUY,BOND,Bond,TEST-BOND,100,0.98,-100.50,-1,-0.5,EUR,bond-1",
                buy("BOND", "TEST-BOND", "bond-2"),
                buy("BOND", "TEST-BOND", "bond-2")
        ));

        assertThat(result.importedRows()).isEqualTo(2);
        assertThat(result.createdAssets()).isEqualTo(1);
        assertThat(result.skippedRows()).isEqualTo(1);
        verify(assets).saveAll(savedAssets.capture());
        assertThat(savedAssets.getValue()).singleElement().satisfies(asset -> {
            assertThat(asset.getAssetType()).isEqualTo(AssetType.OTHER);
            assertThat(asset.getPortfolio()).isSameAs(portfolio);
        });
        verify(transactions).saveAll(savedTransactions.capture());
        var saved = savedTransactions.getValue();
        assertThat(saved.getFirst().getAsset()).isSameAs(saved.getLast().getAsset());
        assertThat(saved.getFirst().getType()).isEqualTo(TransactionType.BUY);
        assertThat(saved.getFirst().getUnitPrice()).isEqualByComparingTo("0.98");
        assertThat(saved.getFirst().getTotalAmount()).isEqualByComparingTo("102");
        assertThat(saved.getFirst().getFees()).isEqualByComparingTo("1");
        assertThat(saved.getFirst().getTaxes()).isEqualByComparingTo("0.50");
    }

    @Test
    void reusesExistingAssetsAndRecognisesLegacyReferences() {
        var existing = new Asset();
        existing.setAssetType(AssetType.ETF);
        when(assets.findAllByIdentifierIgnoreCaseAndPlatformIgnoreCaseAndPortfolioId("TEST-WORLD", "Trade Republic", 7L))
                .thenReturn(List.of(existing));
        when(transactions.existsByImportReferenceInAndAssetPortfolioId(
                argThat(references -> references.stream().anyMatch(reference -> reference.startsWith("tr:"))), eq(7L)))
                .thenReturn(true, false);

        var result = service.importPurchases(csv(
                buy("FUND", "TEST-WORLD", "old-id"),
                buy("FUND", "TEST-WORLD", "new-id")
        ));

        assertThat(result.importedRows()).isEqualTo(1);
        assertThat(result.createdAssets()).isZero();
        assertThat(result.skippedRows()).isEqualTo(1);
        verify(transactions).saveAll(savedTransactions.capture());
        assertThat(savedTransactions.getValue()).singleElement().satisfies(saved -> assertThat(saved.getAsset()).isSameAs(existing));
        verify(assets, org.mockito.Mockito.times(2))
                .findAllByIdentifierIgnoreCaseAndPlatformIgnoreCaseAndPortfolioId("TEST-WORLD", "Trade Republic", 7L);
        verifyNoMoreInteractions(assets);
    }

    @Test
    void explainsInvalidPurchaseDataInPreview() {
        var existing = new Asset();
        existing.setCurrency("USD");
        when(assets.findAllByIdentifierIgnoreCaseAndPlatformIgnoreCaseAndPortfolioId("TEST-USD", "Trade Republic", 7L))
                .thenReturn(List.of(existing));
        var preview = service.preview(csv(
                "2026-04-10T10:00:00Z,BUY,STOCK,Stock,TEST-STOCK,2,50,-101,,,EUR,bad-amount",
                "2026-04-10T10:00:00Z,BUY,CRYPTO,Coin,TEST-COIN,2,50,-100,,,USD,bad-currency",
                "2026-04-10T10:00:00Z,BUY,,Missing,TEST-MISSING,2,50,-100,,,EUR,bad-class",
                buy("STOCK", "TEST-USD", "mismatched-asset")
        ));

        assertThat(preview.importableRows()).isZero();
        assertThat(preview.purchaseRows()).isEqualTo(4);
        assertThat(preview.rows()).extracting(TradeRepublicImportPreviewRow::message)
                .containsExactly("El importe no coincide con unidades × precio", "La moneda debe ser EUR para este importador",
                        "Faltan la clase, el nombre, el identificador o el ID de transacción",
                        "La divisa de la compra no coincide con la del activo existente");
    }

    private static String buy(String assetClass, String symbol, String id) {
        return "2026-04-10T10:00:00Z,BUY," + assetClass + ",Producto," + symbol + ",2,50,-100,,,EUR," + id;
    }

    private static MockMultipartFile csv(String... rows) {
        String header = "datetime,type,asset_class,name,symbol,shares,price,amount,fee,tax,currency,transaction_id";
        String content = header + "\r\n" + String.join("\r\n", rows);
        return new MockMultipartFile("file", "trade-republic.csv", "text/csv", content.getBytes(StandardCharsets.UTF_8));
    }
}
