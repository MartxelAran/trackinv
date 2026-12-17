package com.trackinv.service;

import com.trackinv.dto.WealthDto;
import com.trackinv.model.CashAccount;
import com.trackinv.model.CashBalance;
import com.trackinv.repository.CashAccountRepository;
import com.trackinv.repository.CashBalanceRepository;
import com.trackinv.repository.PortfolioRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

import static java.math.BigDecimal.ZERO;

@Service
public class WealthService {
    private final CurrentUserService users;
    private final CashAccountRepository accounts;
    private final CashBalanceRepository balances;
    private final PortfolioRepository portfolios;
    private final PortfolioEvolutionService evolution;

    public WealthService(CurrentUserService users, CashAccountRepository accounts, CashBalanceRepository balances,
                         PortfolioRepository portfolios, PortfolioEvolutionService evolution) {
        this.users = users;
        this.accounts = accounts;
        this.balances = balances;
        this.portfolios = portfolios;
        this.evolution = evolution;
    }

    @Transactional(readOnly = true)
    public List<WealthDto.Account> accounts() {
        return accountHistory(users.require().getId());
    }

    @Transactional
    public WealthDto.Account createAccount(WealthDto.CreateAccount request) {
        var owner = users.require();
        String currency = request.currency().toUpperCase(Locale.ROOT);
        validateAmount(request.amount(), currency);
        var account = accounts.save(new CashAccount(owner, request.institution().strip(), request.name().strip(),
                currency, request.kind()));
        var balance = balances.save(new CashBalance(account, request.date(), request.amount()));
        return accountResponse(account, List.of(balance));
    }

    @Transactional
    public void updateBalances(WealthDto.BalanceBatch request) {
        var changes = new LinkedHashMap<Long, BigDecimal>();
        for (var entry : request.balances()) {
            if (changes.putIfAbsent(entry.accountId(), entry.amount()) != null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Cada cuenta solo puede aparecer una vez por fecha.");
            }
        }
        var owned = accounts.lockOwnedAccounts(users.require().getId(), changes.keySet());
        if (owned.size() != changes.size()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Alguna de las cuentas seleccionadas no está disponible.");
        }
        var existing = balances.findByAccountIdInAndDate(changes.keySet(), request.date()).stream()
                .collect(Collectors.toMap(row -> row.getAccount().getId(), Function.identity()));
        for (var account : owned) {
            BigDecimal amount = changes.get(account.getId());
            validateAmount(amount, account.getCurrency());
            var balance = existing.get(account.getId());
            if (balance == null) balances.save(new CashBalance(account, request.date(), amount));
            else balance.setAmount(amount);
        }
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public WealthDto.Overview overview() {
        Long owner = users.require().getId();
        LocalDate today = LocalDate.now();
        LocalDate from = today.minusYears(1);
        var currencies = new TreeMap<String, CurrencyData>();
        for (var account : accountHistory(owner)) {
            var history = new TreeMap<LocalDate, BigDecimal>();
            account.history().forEach(balance -> history.put(balance.date(), balance.amount()));
            currencies.computeIfAbsent(account.currency(), CurrencyData::new).accounts.add(new AccountSeries(account, history));
        }

        var warnings = new LinkedHashSet<String>();
        for (var portfolio : portfolios.findByOwnerIdOrderByCreatedAtAscIdAsc(owner)) {
            var result = evolution.wealthEvolution(portfolio, from, today);
            if (!result.currencies().isEmpty()) warnings.addAll(result.warnings());
            for (var series : result.currencies()) {
                var history = series.points().stream().collect(Collectors.toMap(
                        point -> point.date(), point -> new Valuation(point.marketValue(), point.unvaluedPositions())));
                currencies.computeIfAbsent(series.currency(), CurrencyData::new).portfolios.add(
                        new PortfolioSeries(portfolio.getId(), portfolio.getName(), series.points().getFirst().date(), history));
            }
        }
        return new WealthDto.Overview(currencies.values().stream().map(data -> data.response(from, today)).toList(),
                List.copyOf(warnings));
    }

    private List<WealthDto.Account> accountHistory(Long owner) {
        return balances.findOwnerHistory(owner).stream()
                .collect(Collectors.groupingBy(CashBalance::getAccount, LinkedHashMap::new, Collectors.toList()))
                .entrySet().stream().map(entry -> accountResponse(entry.getKey(), entry.getValue())).toList();
    }

    private static WealthDto.Account accountResponse(CashAccount account, List<CashBalance> history) {
        return new WealthDto.Account(account.getId(), account.getInstitution(), account.getName(), account.getKind(),
                account.getCurrency(), history.stream().map(row -> new WealthDto.Balance(row.getDate(), row.getAmount())).toList());
    }

    private static void validateAmount(BigDecimal amount, String code) {
        int digits;
        try {
            digits = Currency.getInstance(code).getDefaultFractionDigits();
        } catch (IllegalArgumentException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Introduce un código de divisa válido, como EUR o USD.");
        }
        if (digits < 0 || digits > 4) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Selecciona una divisa con unidad monetaria definida.");
        }
        if (amount.stripTrailingZeros().scale() > digits) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, code + " permite hasta " + digits + " decimales.");
        }
    }

    private record AccountSeries(WealthDto.Account account, NavigableMap<LocalDate, BigDecimal> balances) {}
    private record Valuation(BigDecimal amount, int missing) {}
    private record PortfolioSeries(Long id, String name, LocalDate firstDate, Map<LocalDate, Valuation> values) {}
    private record InstitutionKey(String name, CashAccount.Kind kind) {}

    private static class CurrencyData {
        private final String currency;
        private final int fractionDigits;
        private final List<AccountSeries> accounts = new ArrayList<>();
        private final List<PortfolioSeries> portfolios = new ArrayList<>();

        CurrencyData(String currency) {
            this.currency = currency;
            this.fractionDigits = displayFractionDigits(currency);
        }

        WealthDto.CurrencyOverview response(LocalDate from, LocalDate today) {
            var institutionTotals = new LinkedHashMap<InstitutionKey, BigDecimal>();
            for (var series : accounts) {
                var balance = series.balances().floorEntry(today);
                if (balance == null) continue;
                var account = series.account();
                institutionTotals.merge(new InstitutionKey(account.institution(), account.kind()), balance.getValue(), BigDecimal::add);
            }
            var institutions = institutionTotals.entrySet().stream()
                    .map(entry -> new WealthDto.Institution(entry.getKey().name(), entry.getKey().kind(), entry.getValue()))
                    .toList();
            var portfolioValues = portfolios.stream().map(series -> {
                var value = series.values().get(today);
                return new WealthDto.PortfolioValue(series.id(), series.name(), round(value.amount()), value.missing());
            }).toList();
            var todayValue = valuation(today);
            BigDecimal cash = institutions.stream().map(WealthDto.Institution::amount).reduce(ZERO, BigDecimal::add);
            BigDecimal investmentValue = todayValue.amount();
            BigDecimal total = cash.add(investmentValue);
            BigDecimal cashPercent = total.signum() == 0 ? ZERO
                    : cash.movePointRight(2).divide(total, 4, RoundingMode.HALF_UP);

            LocalDate first = today;
            for (var account : accounts) if (account.balances().firstKey().isBefore(first)) first = account.balances().firstKey();
            for (var portfolio : portfolios) if (portfolio.firstDate().isBefore(first)) first = portfolio.firstDate();
            List<WealthDto.Point> history = new ArrayList<>();
            for (LocalDate day = first.isBefore(from) ? from : first; !day.isAfter(today); day = day.plusDays(1)) {
                history.add(point(day));
            }
            return new WealthDto.CurrencyOverview(currency, total, cash, investmentValue, todayValue.missing(),
                    cashPercent, institutions, portfolioValues, history, change(history));
        }

        private WealthDto.Change change(List<WealthDto.Point> history) {
            var last = history.getLast();
            if (last.total() == null) return null;
            return history.stream()
                    .filter(point -> point.total() != null && point.date().isBefore(last.date()))
                    .findFirst().map(first -> new WealthDto.Change(first.date(), last.total().subtract(first.total())))
                    .orElse(null);
        }

        private WealthDto.Point point(LocalDate date) {
            BigDecimal cash = ZERO;
            int missingAccounts = 0;
            List<WealthDto.AccountUpdate> updatedAccounts = new ArrayList<>();
            LocalDate oldest = null;
            for (var account : accounts) {
                var balance = account.balances().floorEntry(date);
                if (balance == null) {
                    missingAccounts++;
                } else {
                    cash = cash.add(balance.getValue());
                    if (balance.getKey().equals(date)) {
                        updatedAccounts.add(new WealthDto.AccountUpdate(account.account().name(), account.account().institution()));
                    }
                    if (oldest == null || balance.getKey().isBefore(oldest)) oldest = balance.getKey();
                }
            }
            var valuation = valuation(date);
            BigDecimal availableCash = missingAccounts == 0 ? cash : null;
            BigDecimal investments = valuation.missing() == 0 ? valuation.amount() : null;
            BigDecimal total = availableCash == null || investments == null ? null : availableCash.add(investments);
            return new WealthDto.Point(date, total, availableCash, investments, valuation.missing(), missingAccounts,
                    updatedAccounts, oldest);
        }

        private Valuation valuation(LocalDate date) {
            BigDecimal sum = ZERO;
            int missing = 0;
            for (var portfolio : portfolios) {
                var value = portfolio.values().get(date);
                if (value == null) continue;
                sum = sum.add(round(value.amount()));
                missing += value.missing();
            }
            return new Valuation(sum, missing);
        }

        private BigDecimal round(BigDecimal value) {
            return value.setScale(fractionDigits, RoundingMode.HALF_UP);
        }

        private static int displayFractionDigits(String currency) {
            try {
                int digits = Currency.getInstance(currency).getDefaultFractionDigits();
                return digits < 0 ? 2 : digits;
            } catch (IllegalArgumentException exception) {
                return 2;
            }
        }
    }
}
