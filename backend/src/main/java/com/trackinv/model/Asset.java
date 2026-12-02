
package com.trackinv.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import java.math.BigDecimal;

@Entity
@Table(name = "assets")
public class Asset {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // Nullable only while legacy data awaits explicit ownership during initial setup.
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "portfolio_id")
    private Portfolio portfolio;

    public Portfolio getPortfolio() { return portfolio; }
    public void setPortfolio(Portfolio portfolio) { this.portfolio = portfolio; }

    @Column(nullable = false)
    private String name;

    // ISIN, ticker o identificador de la criptomoneda
    private String identifier;

    // Provider symbol for market history, e.g. VWCE:XETR or BTC/USD.
    @Column(length = 100)
    private String marketSymbol;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private AssetType assetType;

    // MyInvestor, Trade Republic, Binance, etc.
    @Column(nullable = false)
    private String platform;

    @Column(nullable = false, length = 3)
    private String currency = "EUR";

    @Column(precision = 5, scale = 2)
    private BigDecimal targetWeight;

    public BigDecimal getTargetWeight() { return targetWeight; }
    public void setTargetWeight(BigDecimal value) { targetWeight = value; }

    private LocalDateTime createdAt;

    public Asset() {
    }

    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
    }

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getIdentifier() {
        return identifier;
    }

    public String getMarketSymbol() { return marketSymbol; }

    public AssetType getAssetType() {
        return assetType;
    }

    public String getPlatform() {
        return platform;
    }

    public String getCurrency() {
        return currency;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setName(String name) {
        this.name = name;
    }

    public void setIdentifier(String identifier) {
        this.identifier = identifier;
    }

    public void setMarketSymbol(String marketSymbol) { this.marketSymbol = marketSymbol; }

    public void setAssetType(AssetType assetType) {
        this.assetType = assetType;
    }

    public void setPlatform(String platform) {
        this.platform = platform;
    }

    public void setCurrency(String currency) {
        this.currency = currency;
    }
}
