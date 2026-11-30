package com.trackinv.repository;

import com.trackinv.model.MarketDailyPrice;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface MarketDailyPriceRepository extends JpaRepository<MarketDailyPrice, Long> {
    List<MarketDailyPrice> findBySymbolOrderByPriceDateAsc(String symbol);
}
