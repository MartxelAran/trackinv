package com.trackinv.controller;

import com.trackinv.dto.MarketSymbolResponse;
import com.trackinv.exception.PortfolioApiExceptionHandler;
import com.trackinv.model.AssetType;
import com.trackinv.service.MarketSymbolSearchService;
import com.trackinv.service.MarketDataService;
import com.trackinv.dto.MarketReferenceResponse;
import java.time.LocalDate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class MarketSymbolControllerTest {
    private MarketSymbolSearchService service;
    private MockMvc mvc;
    private MarketDataService marketData;

    @BeforeEach
    void setUp() {
        service = mock(MarketSymbolSearchService.class);
        marketData = mock(MarketDataService.class);
        mvc = MockMvcBuilders.standaloneSetup(new MarketSymbolController(service, marketData))
                .setControllerAdvice(new PortfolioApiExceptionHandler()).build();
    }

    @Test
    void checksSelectedReferenceWithExchangeAndCurrency() throws Exception {
        when(marketData.checkReference("0P0001CJGW:OTC", "USD")).thenReturn(
                new MarketReferenceResponse("0P0001CJGW:OTC", "USD", LocalDate.of(2026, 12, 1), List.of()));
        mvc.perform(get("/api/market-data/symbols/check").param("symbol", "0P0001CJGW:OTC").param("currency", "USD"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.marketSymbol").value("0P0001CJGW:OTC"));
        verifyNoInteractions(service);
    }

    @Test
    void returnsPlanRestrictionBeforeReferenceIsSaved() throws Exception {
        when(marketData.checkReference("0P0001CJGW:OTC", "EUR")).thenThrow(
                new ResponseStatusException(HttpStatus.BAD_GATEWAY, "El histórico requiere otro plan"));
        mvc.perform(get("/api/market-data/symbols/check").param("symbol", "0P0001CJGW:OTC"))
                .andExpect(status().isBadGateway()).andExpect(jsonPath("$.detail").value("El histórico requiere otro plan"));
    }

    @Test
    void returnsSymbolDetails() throws Exception {
        when(service.search("gold")).thenReturn(List.of(new MarketSymbolResponse("XAU/EUR", "Gold Spot / Euro",
                "Commodity Aggregate", "", "EUR", "Commodity", "", "XAU/EUR", AssetType.OTHER)));
        mvc.perform(get("/api/market-data/symbols").param("query", "gold"))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].marketSymbol").value("XAU/EUR"))
                .andExpect(jsonPath("$[0].suggestedAssetType").value("OTHER"));
    }

    @Test
    void requiresQueryParameter() throws Exception {
        mvc.perform(get("/api/market-data/symbols")).andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }

    @Test
    void returnsActionableProviderError() throws Exception {
        when(service.search("gold")).thenThrow(new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Configura la clave"));
        mvc.perform(get("/api/market-data/symbols").param("query", "gold"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.detail").value("Configura la clave"));
    }
}
