package com.trackinv.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(name = "market_daily_prices", uniqueConstraints = @UniqueConstraint(
        name = "uk_market_daily_price_symbol_date_currency",
        columnNames = {"symbol", "price_date", "currency"}))
public class MarketDailyPrice {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String symbol;

    @Column(name = "price_date", nullable = false)
    private LocalDate priceDate;

    @Column(nullable = false, length = 3)
    private String currency;

    @Column(nullable = false, precision = 24, scale = 10)
    private BigDecimal close;

    @Column(nullable = false)
    private LocalDateTime fetchedAt;

    protected MarketDailyPrice() { }

    public MarketDailyPrice(String symbol, LocalDate priceDate, String currency, BigDecimal close,
                            LocalDateTime fetchedAt) {
        this.symbol = symbol;
        this.priceDate = priceDate;
        this.currency = currency;
        this.close = close;
        this.fetchedAt = fetchedAt;
    }

    public Long getId() { return id; }
    public String getSymbol() { return symbol; }
    public LocalDate getPriceDate() { return priceDate; }
    public String getCurrency() { return currency; }
    public BigDecimal getClose() { return close; }
    public LocalDateTime getFetchedAt() { return fetchedAt; }

    public void update(BigDecimal close, LocalDateTime fetchedAt) {
        this.close = close;
        this.fetchedAt = fetchedAt;
    }
}
