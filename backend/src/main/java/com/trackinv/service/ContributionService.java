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
    private final AssetRepository assets;
    private final InvestmentTransactionService trades;

    public ContributionService(PortfolioContext context, RecurringContributionRepository plans,
                               ContributionCompletionRepository completions, InvestmentTransactionRepository transactions,
                               AssetRepository assets, InvestmentTransactionService trades) {
        this.assets = assets;
        this.trades = trades;
        this.context = context; this.plans = plans; this.completions = completions; this.transactions = transactions;
    }

    @Transactional public void create(ContributionRequest request) {
        if (request.endDate() != null && request.endDate().isBefore(request.startDate())) throw bad("La fecha final no puede ser anterior al inicio.");
        var plan = new RecurringContribution(); plan.setPortfolio(context.portfolio()); plan.setName(request.name().trim());
        plan.setAmount(request.amount()); plan.setCurrency(request.currency()); plan.setStartDate(request.startDate()); plan.setEndDate(request.endDate());
        if (request.assetId() != null) plan.setAsset(assetFor(plan, request.assetId()));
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
                    actual == null ? null : actual.subtract(amount), plan.getAsset() == null ? null : plan.getAsset().getId(),
                    completion == null && plan.isActive() && due != null && !due.isAfter(LocalDate.now()));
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

    @Transactional(readOnly = true)
    public ContributionResponse.Reminder reminder() {
        Long portfolioId = context.id();
        LocalDate today = LocalDate.now();
        Map<Long, Set<YearMonth>> done = completions.findByPlanPortfolioId(portfolioId).stream()
                .collect(Collectors.groupingBy(c -> c.getPlan().getId(),
                        Collectors.mapping(c -> YearMonth.from(c.getMonth()), Collectors.toSet())));
        long count = 0;
        LocalDate oldest = null;
        String name = null;
        for (var plan : plans.findByPortfolioIdOrderByIdAsc(portfolioId)) {
            if (!plan.isActive() || plan.getStartDate().isAfter(today)) continue;
            var first = YearMonth.from(plan.getStartDate());
            var last = YearMonth.from(plan.getEndDate() != null && plan.getEndDate().isBefore(today)
                    ? plan.getEndDate() : today);
            var due = dueDate(plan, last);
            if (due == null || due.isAfter(today)) last = last.minusMonths(1);
            var completed = done.getOrDefault(plan.getId(), Set.of());
            long remaining = first.until(last, java.time.temporal.ChronoUnit.MONTHS) + 1;
            for (var month : completed) if (!month.isBefore(first) && !month.isAfter(last)) remaining--;
            if (remaining <= 0) continue;
            count += remaining;
            while (completed.contains(first)) first = first.plusMonths(1);
            var date = dueDate(plan, first);
            if (oldest == null || date.isBefore(oldest)) {
                oldest = date;
                name = plan.getName();
            }
        }
        return new ContributionResponse.Reminder(count, oldest, name);
    }

    private Asset assetFor(RecurringContribution plan, Long assetId) {
        var asset = assets.findByIdAndPortfolioId(assetId, context.id())
                .orElseThrow(() -> bad("Selecciona un activo de esta cartera."));
        if (!asset.getCurrency().equals(plan.getCurrency())) throw bad("La divisa del activo no coincide con el plan.");
        if (plan.getAsset() != null && !plan.getAsset().getId().equals(assetId))
            throw bad("Selecciona el activo del plan.");
        return asset;
    }

    @Transactional(readOnly = true)
    public TransactionPreviewResponse preview(Long id, String month, ContributionPurchase input) {
        return TransactionPreviewResponse.from(trades.preview(preparePurchase(id, month, input)));
    }

    @Transactional
    public TransactionPreviewResponse purchase(Long id, String month, ContributionPurchase input) {
        var trade = trades.create(preparePurchase(id, month, input));
        complete(id, month, trade.id(), Boolean.TRUE.equals(input.confirmDifference()));
        return TransactionPreviewResponse.from(trade);
    }

    private TransactionRequest preparePurchase(Long id, String selectedMonth, ContributionPurchase input) {
        var plan = owned(id);
        var month = month(selectedMonth);
        var due = dueDate(plan, month);
        var today = LocalDate.now();
        if (!plan.isActive() || due == null || due.isAfter(today))
            throw bad("Solo puedes confirmar una aportación activa desde su fecha prevista.");
        if (!month.equals(YearMonth.from(input.date())) || input.date().isAfter(today))
            throw bad("Indica la fecha real de compra dentro del mes de la aportación, hasta hoy.");
        if (completions.findByPlanIdAndMonth(id, month.atDay(1)).isPresent())
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Esta aportación ya está completada.");
        assetFor(plan, input.assetId());
        if ((input.unitPrice() == null) == (input.quantity() == null))
            throw bad("Indica el precio unitario o las unidades compradas.");
        var net = input.amount().subtract(input.fees()).subtract(input.taxes());
        if (net.signum() <= 0) throw bad("El total pagado debe superar las comisiones e impuestos.");
        var price = input.unitPrice();
        if (price == null) {
            price = net.divide(input.quantity(), 8, java.math.RoundingMode.HALF_UP);
            if (price.signum() <= 0 || price.precision() - price.scale() > 12 ||
                    price.multiply(input.quantity()).setScale(2, java.math.RoundingMode.HALF_UP).compareTo(net) != 0)
                throw bad("El precio calculado no reproduce el importe al céntimo. Indica el precio ejecutado.");
        }
        return new TransactionRequest(input.assetId(), TransactionType.BUY, input.date(), input.time(),
                input.quantity(), price, input.fees(), input.taxes(), input.quantity() == null ? input.amount() : null, null);
    }

    @Transactional public void complete(Long id, String selectedMonth, Long transactionId, boolean confirmDifference) {
        var plan = owned(id); YearMonth month = month(selectedMonth); LocalDate due = dueDate(plan, month);
        if (!plan.isActive() || due == null) throw bad("El plan debe estar activo y dentro de su periodo.");
        var transaction = transactions.findByIdAndAssetPortfolioId(transactionId, context.id()).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Compra no encontrada en la cartera activa."));
        if (plan.getAsset() != null && !plan.getAsset().getId().equals(transaction.getAsset().getId()))
            throw bad("La compra debe corresponder al activo del plan.");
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

    @Transactional
    public void delete(Long id) {
        var plan = owned(id);
        completions.deleteByPlanId(plan.getId());
        plans.delete(plan);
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
