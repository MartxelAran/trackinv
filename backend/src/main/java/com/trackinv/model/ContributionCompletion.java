package com.trackinv.model;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDate;

@Entity
@Table(name = "contribution_completions", uniqueConstraints = {
        @UniqueConstraint(name = "uk_contribution_plan_month", columnNames = {"plan_id", "month_date"}),
        @UniqueConstraint(name = "uk_contribution_transaction", columnNames = "transaction_id")})
public class ContributionCompletion {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "plan_id", nullable = false)
    private RecurringContribution plan;
    @Column(name = "month_date", nullable = false) private LocalDate month;
    @Column(nullable = false) private LocalDate dueDate;
    @Column(nullable = false, precision = 18, scale = 2) private BigDecimal plannedAmount;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "transaction_id", nullable = false)
    private InvestmentTransaction transaction;
    public Long getId() { return id; }
    public RecurringContribution getPlan() { return plan; }
    public void setPlan(RecurringContribution value) { plan = value; }
    public LocalDate getMonth() { return month; }
    public void setMonth(LocalDate value) { month = value; }
    public LocalDate getDueDate() { return dueDate; }
    public void setDueDate(LocalDate value) { dueDate = value; }
    public BigDecimal getPlannedAmount() { return plannedAmount; }
    public void setPlannedAmount(BigDecimal value) { plannedAmount = value; }
    public InvestmentTransaction getTransaction() { return transaction; }
    public void setTransaction(InvestmentTransaction value) { transaction = value; }
}
