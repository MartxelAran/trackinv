package com.trackinv.model;

import jakarta.persistence.*;

@Entity
@Table(name = "cash_accounts", indexes = @Index(name = "idx_cash_accounts_owner", columnList = "owner_id"))
public class CashAccount {
    public enum Kind { BANK, BROKER }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "owner_id", nullable = false)
    private AppUser owner;

    @Column(nullable = false, length = 100)
    private String institution;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(nullable = false, length = 3)
    private String currency;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private Kind kind;

    protected CashAccount() {}

    public CashAccount(AppUser owner, String institution, String name, String currency, Kind kind) {
        this.owner = owner;
        this.institution = institution;
        this.name = name;
        this.currency = currency;
        this.kind = kind;
    }

    public Long getId() { return id; }
    public String getInstitution() { return institution; }
    public String getName() { return name; }
    public String getCurrency() { return currency; }
    public Kind getKind() { return kind; }
}
