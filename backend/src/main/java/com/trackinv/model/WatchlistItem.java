package com.trackinv.model;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "watchlist_items", uniqueConstraints = @UniqueConstraint(name = "uk_watchlist_symbol_currency", columnNames = {"portfolio_id", "symbol", "currency"}))
public class WatchlistItem {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "portfolio_id", nullable = false) private Portfolio portfolio;
    @Column(nullable = false, length = 255) private String name;
    @Column(nullable = false, length = 100) private String symbol;
    @Column(nullable = false, length = 3) private String currency;
    @Column(length = 1000) private String notes;
    @Column(nullable = false) private Instant createdAt = Instant.now();
    public Long getId() { return id; }
    public Portfolio getPortfolio() { return portfolio; }
    public void setPortfolio(Portfolio value) { portfolio = value; }
    public String getName() { return name; }
    public void setName(String value) { name = value; }
    public String getSymbol() { return symbol; }
    public void setSymbol(String value) { symbol = value; }
    public String getCurrency() { return currency; }
    public void setCurrency(String value) { currency = value; }
    public String getNotes() { return notes; }
    public void setNotes(String value) { notes = value; }
    public Instant getCreatedAt() { return createdAt; }
}
