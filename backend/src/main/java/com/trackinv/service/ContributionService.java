package com.trackinv.service;

import com.trackinv.dto.*;
import com.trackinv.model.*;
import com.trackinv.repository.*;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class ContributionService {
    private final PortfolioContext context;
    private final RecurringContributionRepository plans;
    private final ContributionCompletionRepository completions;
    private final InvestmentTransactionRepository transactions;
    public ContributionService(PortfolioContext context, RecurringContributionRepository plans,
                               ContributionCompletionRepository completions, InvestmentTransactionRepository transactions) {
        this.context = context; this.plans = plans; this.completions = completions; this.transactions = transactions;
    }

    @Transactional public void create(ContributionRequest request) {
        if (request.endDate() != null && request.endDate().isBefore(request.startDate())) throw bad("La fecha final no puede ser anterior al inicio.");
        var plan = new RecurringContribution(); plan.setPortfolio(context.portfolio()); plan.setName(request.name().trim());
        plan.setAmount(request.amount()); plan.setCurrency(request.currency()); plan.setStartDate(request.startDate()); plan.setEndDate(request.endDate());
        plans.save(plan);
    }

    @Transactional public void setActive(Long id, boolean active) { owned(id).setActive(active); }

    @Transactional(readOnly = true) public ContributionResponse list(String selectedMonth) {
        YearMonth month = month(selectedMonth);
        Long portfolioId = context.id();
        Map<Long, ContributionCompletion> done = completions.findForMonth(portfolioId, month.atDay(1)).stream()
                .collect(Collectors.toMap(row -> row.getPlan().getId(), Function.identity()));
        List<ContributionResponse.Row> rows = plans.findByPortfolioIdOrderByIdAsc(portfolioId).stream().map(plan -> {
            ContributionCompletion completion = done.get(plan.getId());
            LocalDate due = completion == null ? dueDate(plan, month) : completion.getDueDate();
            String status = completion != null ? "COMPLETED" : due == null ? "OUTSIDE_PERIOD" : !plan.isActive() ? "PAUSED"
                    : due.isBefore(LocalDate.now()) ? "OVERDUE" : "PENDING";
            BigDecimal amount = completion == null ? plan.getAmount() : completion.getPlannedAmount();
            BigDecimal actual = completion == null ? null : completion.getTransaction().getTotalAmount();
            return new ContributionResponse.Row(plan.getId(), plan.getName(), plan.getCurrency(), amount,
                    plan.getStartDate(), plan.getEndDate(), plan.isActive(), due, status,
                    completion == null ? null : completion.getTransaction().getId(), actual,
                    actual == null ? null : actual.subtract(amount));
        }).toList();
        Map<String, BigDecimal[]> sums = new TreeMap<>();
        for (var row : rows) {
            if (row.status().equals("PAUSED") || row.status().equals("OUTSIDE_PERIOD")) continue;
            var total = sums.computeIfAbsent(row.currency(), ignored -> new BigDecimal[]{BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO});
            total[0] = total[0].add(row.amount());
            if (row.status().equals("COMPLETED")) total[1] = total[1].add(row.actualAmount());
            else total[2] = total[2].add(row.amount());
        }
        return new ContributionResponse(month.toString(), rows, sums.entrySet().stream()
                .map(entry -> new ContributionResponse.Totals(entry.getKey(), entry.getValue()[0], entry.getValue()[1], entry.getValue()[2])).toList());
    }

    @Transactional public void complete(Long id, String selectedMonth, Long transactionId, boolean confirmDifference) {
        var plan = owned(id); YearMonth month = month(selectedMonth); LocalDate due = dueDate(plan, month);
        if (!plan.isActive() || due == null) throw bad("El plan debe estar activo y dentro de su periodo.");
        var transaction = transactions.findByIdAndAssetPortfolioId(transactionId, context.id()).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Compra no encontrada en la cartera activa."));
        if (transaction.getType() != TransactionType.BUY || !transaction.getAsset().getCurrency().equals(plan.getCurrency())
                || !YearMonth.from(transaction.getDate()).equals(month) || transaction.getDate().isAfter(LocalDate.now())) {
            throw bad("Selecciona una compra ya realizada, de la misma divisa y del mes de la aportación.");
        }
        if (transaction.isTotalAmountEstimated() || transaction.isDateIsOrderDate()) throw bad("La compra tiene un importe estimado o una fecha de orden. Verifica el importe y la fecha ejecutados antes de vincularla.");
        if (transaction.getTotalAmount().compareTo(plan.getAmount()) != 0 && !confirmDifference) {
            throw bad("La compra es de " + transaction.getTotalAmount().toPlainString() + " " + plan.getCurrency()
                    + " y el plan es de " + plan.getAmount().toPlainString() + ". Confirma la diferencia para vincularla.");
        }
        var existing = completions.findByPlanIdAndMonth(id, month.atDay(1));
        if (existing.isPresent()) {
            if (existing.get().getTransaction().getId().equals(transactionId)) return;
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Esta aportación ya está completada. Desvincula la compra antes de elegir otra.");
        }
        if (completions.existsByTransactionId(transactionId)) throw new ResponseStatusException(HttpStatus.CONFLICT, "Esta compra ya está vinculada a otra aportación.");
        var completion = new ContributionCompletion(); completion.setPlan(plan); completion.setMonth(month.atDay(1));
        completion.setDueDate(due); completion.setPlannedAmount(plan.getAmount()); completion.setTransaction(transaction);
        try { completions.saveAndFlush(completion); }
        catch (DataIntegrityViolationException conflict) { throw new ResponseStatusException(HttpStatus.CONFLICT, "La aportación o compra acaba de ser vinculada. Actualiza el calendario."); }
    }

    @Transactional public void undo(Long id, String selectedMonth) {
        owned(id); completions.findByPlanIdAndMonth(id, month(selectedMonth).atDay(1)).ifPresent(completions::delete);
    }

    private RecurringContribution owned(Long id) {
        return plans.findByIdAndPortfolioId(id, context.id()).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Plan no encontrado."));
    }
    static LocalDate dueDate(RecurringContribution plan, YearMonth month) {
        LocalDate due = month.atDay(Math.min(plan.getStartDate().getDayOfMonth(), month.lengthOfMonth()));
        return due.isBefore(plan.getStartDate()) || plan.getEndDate() != null && due.isAfter(plan.getEndDate()) ? null : due;
    }
    private YearMonth month(String value) {
        try { return value == null ? YearMonth.now() : YearMonth.parse(value); }
        catch (DateTimeParseException failure) { throw bad("Selecciona un mes válido (AAAA-MM)."); }
    }
    private ResponseStatusException bad(String reason) { return new ResponseStatusException(HttpStatus.BAD_REQUEST, reason); }
}
