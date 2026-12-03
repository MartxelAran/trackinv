package com.trackinv.service;

import com.trackinv.model.*;
import com.trackinv.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class PortfolioEvolutionServiceTest {
    AssetRepository assets=mock(AssetRepository.class);
    InvestmentTransactionRepository trades=mock(InvestmentTransactionRepository.class);
    MarketDailyPriceRepository prices=mock(MarketDailyPriceRepository.class);
    MarketSymbolMetadataRepository metadata=mock(MarketSymbolMetadataRepository.class);
    PortfolioContext context=mock(PortfolioContext.class);
    PortfolioEvolutionService service=new PortfolioEvolutionService(assets,trades,prices,metadata,context);
    Asset asset;
    @BeforeEach void setup() {
        asset=mock(Asset.class); when(asset.getId()).thenReturn(1L); when(asset.getName()).thenReturn("Fondo"); when(asset.getCurrency()).thenReturn("EUR"); when(asset.getMarketSymbol()).thenReturn("ETF");
        when(context.id()).thenReturn(10L); when(assets.findAllByPortfolioId(10L)).thenReturn(List.of(asset));
        when(metadata.findById(anyString())).thenReturn(Optional.empty());
    }
    InvestmentTransaction trade(long id,TransactionType type,String date,String qty,String total) {
        var t=new InvestmentTransaction(); org.springframework.test.util.ReflectionTestUtils.setField(t,"id",id); t.setAsset(asset); t.setDate(LocalDate.parse(date)); t.setTime(LocalTime.NOON); t.setType(type); t.setQuantity(qty==null?null:new BigDecimal(qty)); t.setTotalAmount(new BigDecimal(total)); return t;
    }
    MarketDailyPrice price(String symbol,String day,String currency,String close) { return new MarketDailyPrice(symbol,LocalDate.parse(day),currency,new BigDecimal(close),LocalDateTime.now()); }
    @Test void fifoPartialSalesAndSeparateCashFlowsUseRecordedAmounts() {
        var buy=trade(1,TransactionType.BUY,"2026-01-01","10","101.00"); buy.setUnitPrice(new BigDecimal("10"));
        var second=trade(2,TransactionType.BUY,"2026-01-02","5","60.00"); second.setUnitPrice(new BigDecimal("12"));
        when(trades.findAllWithAssetByPortfolioId(10L)).thenReturn(List.of(second,buy,trade(3,TransactionType.SELL,"2026-01-03","12","179"),trade(4,TransactionType.DIVIDEND,"2026-01-03",null,"2"),trade(5,TransactionType.FEE,"2026-01-03",null,"1")));
        when(prices.findBySymbolOrderByPriceDateAsc("ETF")).thenReturn(List.of(price("ETF","2026-01-01","EUR","100"),price("ETF","2026-01-02","EUR","120"),price("ETF","2026-01-03","EUR","150")));
        var rows=service.evolution(LocalDate.parse("2026-01-01"),LocalDate.parse("2026-01-03")).currencies().getFirst().points();
        assertThat(rows.get(0).marketValue()).isEqualByComparingTo("100");
        assertThat(rows.get(1).marketValue()).isEqualByComparingTo("180");
        assertThat(rows.get(2).marketValue()).isEqualByComparingTo("45");
        assertThat(rows.get(2).netInvested()).isEqualByComparingTo("-18");
        assertThat(rows.get(2).gainLoss()).isEqualByComparingTo("64");
    }
    @Test void missingBasisMakesValueNullUntilThatLotIsSold() {
        when(trades.findAllWithAssetByPortfolioId(10L)).thenReturn(List.of(trade(1,TransactionType.BUY,"2026-01-01","1","10"),trade(2,TransactionType.SELL,"2026-01-03","1","12")));
        when(prices.findBySymbolOrderByPriceDateAsc("ETF")).thenReturn(List.of(price("ETF","2026-01-02","EUR","100")));
        var rows=service.evolution(LocalDate.parse("2026-01-02"),LocalDate.parse("2026-01-03")).currencies().getFirst().points();
        assertThat(rows.getFirst().marketValue()).isNull(); assertThat(rows.getFirst().gainLoss()).isNull(); assertThat(rows.getFirst().unvaluedPositions()).isEqualTo(1);
        assertThat(rows.getLast().marketValue()).isEqualByComparingTo("0"); assertThat(rows.getLast().gainLoss()).isEqualByComparingTo("2");
    }
    @Test void staleQuotesCreateGapsWithoutUsingFutureQuotes() {
        when(trades.findAllWithAssetByPortfolioId(10L)).thenReturn(List.of(trade(1,TransactionType.BUY,"2026-01-01","1","10")));
        when(prices.findBySymbolOrderByPriceDateAsc("ETF")).thenReturn(List.of(price("ETF","2026-01-01","EUR","100"),price("ETF","2026-01-10","EUR","200")));
        var rows=service.evolution(LocalDate.parse("2026-01-08"),LocalDate.parse("2026-01-10")).currencies().getFirst().points();
        assertThat(rows.get(0).marketValue()).isEqualByComparingTo("10"); assertThat(rows.get(1).marketValue()).isNull(); assertThat(rows.get(2).marketValue()).isEqualByComparingTo("20");
    }
    @Test void missingQuantitiesStayExplicitAndNeverProducePartialTotals() {
        var incomplete=trade(1,TransactionType.BUY,"2026-01-01",null,"10"); incomplete.setTotalAmountEstimated(true);
        when(trades.findAllWithAssetByPortfolioId(10L)).thenReturn(List.of(incomplete)); when(prices.findBySymbolOrderByPriceDateAsc("ETF")).thenReturn(List.of());
        var point=service.evolution(LocalDate.parse("2026-01-01"),LocalDate.parse("2026-01-01")).currencies().getFirst().points().getFirst();
        assertThat(point.netInvested()).isEqualByComparingTo("10"); assertThat(point.marketValue()).isNull(); assertThat(point.quantitiesComplete()).isFalse(); assertThat(point.estimatedAmountsIncluded()).isTrue();
    }
    @Test void historicalFxUsesTheRateAtEachClose() {
        when(trades.findAllWithAssetByPortfolioId(10L)).thenReturn(List.of(trade(1,TransactionType.BUY,"2026-01-01","1","100")));
        when(prices.findBySymbolOrderByPriceDateAsc("ETF")).thenReturn(List.of(price("ETF","2026-01-01","USD","100"),price("ETF","2026-01-02","USD","120")));
        when(prices.findBySymbolOrderByPriceDateAsc("EUR/USD")).thenReturn(List.of(price("EUR/USD","2026-01-01","USD","1"),price("EUR/USD","2026-01-02","USD","2")));
        var point=service.evolution(LocalDate.parse("2026-01-02"),LocalDate.parse("2026-01-02")).currencies().getFirst().points().getFirst();
        assertThat(point.marketValue()).isEqualByComparingTo("60");
    }
    @Test void separateCurrenciesNeverBecomeOneTotal() {
        Asset usd=mock(Asset.class); when(usd.getId()).thenReturn(2L); when(usd.getCurrency()).thenReturn("USD");
        when(assets.findAllByPortfolioId(10L)).thenReturn(List.of(asset,usd)); when(prices.findBySymbolOrderByPriceDateAsc("ETF")).thenReturn(List.of());
        when(trades.findAllWithAssetByPortfolioId(10L)).thenReturn(List.of(trade(1,TransactionType.BUY,"2026-01-01","1","10")));
        assertThat(service.evolution(LocalDate.parse("2026-01-01"),LocalDate.parse("2026-01-01")).currencies()).extracting(row->row.currency()).containsExactly("EUR","USD");
    }
    @Test void invalidAndFutureRangesAreRejected() {
        when(trades.findAllWithAssetByPortfolioId(10L)).thenReturn(List.of());
        assertThatThrownBy(()->service.evolution(LocalDate.now(),LocalDate.now().minusDays(1))).hasMessageContaining("400");
        assertThatThrownBy(()->service.evolution(LocalDate.now(),LocalDate.now().plusDays(1))).hasMessageContaining("400");
        assertThatThrownBy(()->service.evolution(LocalDate.of(1800,1,1),LocalDate.now())).hasMessageContaining("400");
    }
}
