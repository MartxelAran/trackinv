package com.trackinv.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.LocalDateTime;

@Entity
@Table(name = "market_symbol_metadata")
public class MarketSymbolMetadata {
    @Id
    @Column(length = 100)
    private String symbol;

    @Column(length = 255)
    private String name;

    @Column(length = 100)
    private String exchange;

    @Column(length = 3)
    private String currency;

    @Column(nullable = false)
    private LocalDateTime updatedAt;

    private LocalDateTime lastAttemptAt;

    @Column(length = 500)
    private String historyWarning;
    @Column(length = 1000)
    private String lastError;

    protected MarketSymbolMetadata() { }

    public MarketSymbolMetadata(String symbol, String name, String exchange, String currency,
                                LocalDateTime updatedAt) {
        this.symbol = symbol;
        this.name = name;
        this.exchange = exchange;
        this.currency = currency;
        this.updatedAt = updatedAt;
    }

    public String getSymbol() { return symbol; }
    public String getName() { return name; }
    public String getExchange() { return exchange; }
    public String getCurrency() { return currency; }
    public LocalDateTime getLastAttemptAt() { return lastAttemptAt; }
    public String getHistoryWarning() { return historyWarning; }
    public String getLastError() { return lastError; }
    public void setLastError(String value) { lastError = value; }
    public void setHistoryWarning(String historyWarning) { this.historyWarning = historyWarning; }

    public void markAttempt(LocalDateTime attemptedAt) { this.lastAttemptAt = attemptedAt; }

    public void update(String name, String exchange, String currency, LocalDateTime updatedAt) {
        this.name = name;
        this.exchange = exchange;
        this.currency = currency;
        this.updatedAt = updatedAt;
    }
}
