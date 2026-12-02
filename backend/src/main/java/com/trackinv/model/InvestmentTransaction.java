
package com.trackinv.model;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;

@Entity
@Table(name = "investment_transactions")
public class InvestmentTransaction {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "asset_id", nullable = false)
    private Asset asset;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private TransactionType type;

    @Column(nullable = false)
    private LocalDate date;

    // Existing transactions receive midnight when the database adds this column.
    @Column(nullable = false, columnDefinition = "TIME DEFAULT '00:00:00'")
    private LocalTime time = LocalTime.MIDNIGHT;

    // Participaciones o unidades compradas/vendidas
    @Column(precision = 20, scale = 8)
    private BigDecimal quantity;

    // Precio por participación o unidad
    @Column(precision = 20, scale = 8)
    private BigDecimal unitPrice;

    @Column(nullable = false, precision = 20, scale = 2)
    private BigDecimal fees = BigDecimal.ZERO;

    @Column(nullable = false, precision = 20, scale = 2, columnDefinition = "NUMERIC(20,2) DEFAULT 0")
    private BigDecimal taxes = BigDecimal.ZERO;

    // Importe total de la operación
    @Column(nullable = false, precision = 20, scale = 2)
    private BigDecimal totalAmount;

    @Column(nullable = false, columnDefinition = "BOOLEAN DEFAULT FALSE")
    private boolean totalAmountEstimated;

    @Column(nullable = false, columnDefinition = "BOOLEAN DEFAULT FALSE")
    private boolean dateIsOrderDate;

    @Column(unique = true, length = 64)
    private String importReference;

    @Column(columnDefinition = "TEXT")
    private String notes;

    public InvestmentTransaction() {
    }

    public Long getId() {
        return id;
    }

    public Asset getAsset() {
        return asset;
    }

    public TransactionType getType() {
        return type;
    }

    public LocalDate getDate() {
        return date;
    }

    public LocalTime getTime() {
        return time;
    }

    public BigDecimal getQuantity() {
        return quantity;
    }

    public BigDecimal getUnitPrice() {
        return unitPrice;
    }

    public BigDecimal getFees() {
        return fees;
    }

    public BigDecimal getTaxes() {
        return taxes;
    }

    public BigDecimal getTotalAmount() {
        return totalAmount;
    }

    public boolean isTotalAmountEstimated() {
        return totalAmountEstimated;
    }

    public boolean isDateIsOrderDate() {
        return dateIsOrderDate;
    }

    public String getImportReference() {
        return importReference;
    }

    public String getNotes() {
        return notes;
    }

    public void setAsset(Asset asset) {
        this.asset = asset;
    }

    public void setType(TransactionType type) {
        this.type = type;
    }

    public void setDate(LocalDate date) {
        this.date = date;
    }

    public void setTime(LocalTime time) {
        this.time = time;
    }

    public void setQuantity(BigDecimal quantity) {
        this.quantity = quantity;
    }

    public void setUnitPrice(BigDecimal unitPrice) {
        this.unitPrice = unitPrice;
    }

    public void setFees(BigDecimal fees) {
        this.fees = fees;
    }

    public void setTaxes(BigDecimal taxes) {
        this.taxes = taxes;
    }

    public void setTotalAmount(BigDecimal totalAmount) {
        this.totalAmount = totalAmount;
    }

    public void setTotalAmountEstimated(boolean totalAmountEstimated) {
        this.totalAmountEstimated = totalAmountEstimated;
    }

    public void setDateIsOrderDate(boolean dateIsOrderDate) {
        this.dateIsOrderDate = dateIsOrderDate;
    }

    public void setImportReference(String importReference) {
        this.importReference = importReference;
    }

    public void setNotes(String notes) {
        this.notes = notes;
    }
}
