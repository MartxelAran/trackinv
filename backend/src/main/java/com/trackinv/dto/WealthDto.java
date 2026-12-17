package com.trackinv.dto;

import com.trackinv.model.CashAccount.Kind;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public final class WealthDto {
    private WealthDto() {}

    public record CreateAccount(
            @NotBlank @Size(max = 100) String institution,
            @NotBlank @Size(max = 100) String name,
            @NotNull Kind kind,
            @NotBlank @Pattern(regexp = "[A-Za-z]{3}") String currency,
            @NotNull @PastOrPresent LocalDate date,
            @NotNull @PositiveOrZero @Digits(integer = 12, fraction = 4) BigDecimal amount) {}

    public record BalanceUpdate(@NotNull @Positive Long accountId,
                                @NotNull @PositiveOrZero @Digits(integer = 12, fraction = 4) BigDecimal amount) {}

    public record BalanceBatch(@NotNull @PastOrPresent LocalDate date,
                               @NotEmpty List<@NotNull @Valid BalanceUpdate> balances) {}

    public record Balance(LocalDate date, BigDecimal amount) {}

    public record Account(Long id, String institution, String name, Kind kind, String currency, List<Balance> history) {}

    public record Overview(List<CurrencyOverview> currencies, List<String> warnings) {}

    public record CurrencyOverview(String currency, BigDecimal knownTotal, BigDecimal cash, BigDecimal investments,
                                   int unvaluedPositions, BigDecimal cashPercent, List<Institution> institutions,
                                   List<PortfolioValue> portfolios, List<Point> history, Change change) {}

    public record Institution(String name, Kind kind, BigDecimal amount) {}

    public record PortfolioValue(Long id, String name, BigDecimal amount, int unvaluedPositions) {}

    public record Point(LocalDate date, BigDecimal total, BigDecimal cash, BigDecimal investments,
                        int unvaluedPositions, int missingAccounts, List<AccountUpdate> updatedAccounts, LocalDate oldestBalanceDate) {}

    public record AccountUpdate(String name, String institution) {}

    public record Change(LocalDate from, BigDecimal amount) {}
}
