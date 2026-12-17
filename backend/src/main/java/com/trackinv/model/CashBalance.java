package com.trackinv.model;

import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.LocalDate;

@Entity
@Table(name = "cash_balances", uniqueConstraints = @UniqueConstraint(
        name = "uk_cash_balance_account_date", columnNames = {"account_id", "balance_date"}))
public class CashBalance {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "account_id", nullable = false)
    private CashAccount account;

    @Column(name = "balance_date", nullable = false)
    private LocalDate date;

    @Column(nullable = false, precision = 16, scale = 4)
    private BigDecimal amount;

    protected CashBalance() {}

    public CashBalance(CashAccount account, LocalDate date, BigDecimal amount) {
        this.account = account;
        this.date = date;
        this.amount = amount;
    }

    public CashAccount getAccount() { return account; }
    public LocalDate getDate() { return date; }
    public BigDecimal getAmount() { return amount; }
    public void setAmount(BigDecimal amount) { this.amount = amount; }
}
