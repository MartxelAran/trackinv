package com.trackinv.service;

import com.trackinv.dto.AssetRequest;
import com.trackinv.model.Asset;
import com.trackinv.model.AssetType;
import com.trackinv.repository.AssetRepository;
import com.trackinv.repository.InvestmentTransactionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class AssetReferenceTest {
    private final AssetRepository assets = mock(AssetRepository.class);
    private final MarketDataService market = mock(MarketDataService.class);
    private final PortfolioContext context = mock(PortfolioContext.class);
    private final AssetService service = new AssetService(assets, mock(InvestmentTransactionRepository.class), context, market);
    private Asset asset;

    @BeforeEach void setUp() {
        asset = new Asset();
        asset.setName("Mi fondo"); asset.setMarketSymbol("EEM:NYSE");
        when(context.id()).thenReturn(10L);
        when(assets.findByIdAndPortfolioId(1L, 10L)).thenReturn(Optional.of(asset));
    }

    private AssetRequest request(String symbol) {
        return new AssetRequest("Mi fondo", null, AssetType.FUND, "MyInvestor", "USD", symbol);
    }

    @Test void unavailableReferencePreservesExistingAsset() {
        when(market.checkReference("0P0001CJGW:OTC", "USD")).thenThrow(
                new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Su histórico requiere otro plan"));
        assertThatThrownBy(() -> service.update(1L, request("0P0001CJGW:OTC")))
                .isInstanceOf(ResponseStatusException.class);
        assertThat(asset.getMarketSymbol()).isEqualTo("EEM:NYSE");
        verify(assets, never()).save(any());
    }

    @Test void validReferenceKeepsSelectedMarket() {
        when(assets.save(asset)).thenReturn(asset);
        assertThat(service.update(1L, request(" msft:nasdaq ")).marketSymbol()).isEqualTo("MSFT:NASDAQ");
        verify(market).checkReference("MSFT:NASDAQ", "USD");
    }

    @Test void unavailableReferenceCannotBeAssignedOnCreationEither() {
        when(market.checkReference("0P0001CJGW:OTC", "USD")).thenThrow(
                new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Su histórico requiere otro plan"));
        assertThatThrownBy(() -> service.create(request("0P0001CJGW:OTC")))
                .isInstanceOf(ResponseStatusException.class);
        verify(assets, never()).save(any());
    }

    @Test void canRemoveUnavailableReferenceWithoutProviderAccess() {
        when(assets.save(asset)).thenReturn(asset);
        assertThat(service.update(1L, request(" ")).marketSymbol()).isNull();
        verifyNoInteractions(market);
    }

    @Test void editingOtherDetailsDoesNotRequireProviderAccessAgain() {
        when(assets.save(asset)).thenReturn(asset);
        service.update(1L, request("EEM:NYSE"));
        verifyNoInteractions(market);
    }

    @Test void checksOwnershipBeforeContactingProvider() {
        when(assets.findByIdAndPortfolioId(1L, 10L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.update(1L, request("MSFT:NASDAQ")))
                .isInstanceOfSatisfying(ResponseStatusException.class, error -> assertThat(error.getStatusCode().value()).isEqualTo(404));
        verifyNoInteractions(market);
    }
}
