package com.trackinv.repository;

import com.trackinv.model.MarketDailyPrice;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface MarketDailyPriceRepository extends JpaRepository<MarketDailyPrice, Long> {
    List<MarketDailyPrice> findBySymbolOrderByPriceDateAsc(String symbol);
    Optional<MarketDailyPrice> findFirstBySymbolOrderByPriceDateDesc(String symbol);
    Optional<MarketDailyPrice> findFirstBySymbolAndCurrencyOrderByPriceDateDesc(String symbol, String currency);
}
