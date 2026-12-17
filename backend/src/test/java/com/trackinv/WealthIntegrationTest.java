package com.trackinv;

import com.trackinv.model.*;
import com.trackinv.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Locale;
import java.util.UUID;

import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class WealthIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired AppUserRepository users;
    @Autowired PortfolioRepository portfolios;
    @Autowired AssetRepository assets;
    @Autowired InvestmentTransactionRepository trades;
    @Autowired MarketDailyPriceRepository prices;

    private AppUser owner;
    private AppUser other;
    private final LocalDate today = LocalDate.now();

    @BeforeEach
    void setUp() {
        owner = createUser();
        other = createUser();
    }

    @Test
    void sameDateCorrectionsPreserveEarlierBalancesAndBatchMovesDoNotAlterNetCash() throws Exception {
        var firstDate = today.minusDays(2);
        long bank = account(owner, firstDate, "BANK", "EUR", "1000");
        long broker = account(owner, firstDate, "BROKER", "EUR", "0");
        account(owner, today, "BANK", "USD", "250");

        String batch = """
                {"date":"%s","balances":[{"accountId":%d,"amount":"750"},{"accountId":%d,"amount":"250"}]}
                """.formatted(today, bank, broker);
        for (int attempt = 0; attempt < 2; attempt++) {
            mvc.perform(put("/api/wealth/balances").with(user(owner.getEmail())).with(csrf())
                    .contentType(MediaType.APPLICATION_JSON).content(batch)).andExpect(status().isNoContent());
        }

        mvc.perform(get("/api/wealth").with(user(owner.getEmail())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.currencies[0].currency").value("EUR"))
                .andExpect(jsonPath("$.currencies[0].knownTotal").value(1000))
                .andExpect(jsonPath("$.currencies[0].history[0].total").value(1000))
                .andExpect(jsonPath("$.currencies[0].history[1].oldestBalanceDate").value(firstDate.toString()))
                .andExpect(jsonPath("$.currencies[0].history[2].total").value(1000))
                .andExpect(jsonPath("$.currencies[0].history[2].updatedAccounts.length()").value(2))
                .andExpect(jsonPath("$.currencies[0].change.amount").value(0))
                .andExpect(jsonPath("$.currencies[1].knownTotal").value(250));
        mvc.perform(get("/api/wealth/accounts").with(user(owner.getEmail())))
                .andExpect(jsonPath("$[1].kind").value("BROKER"))
                .andExpect(jsonPath("$[1].history.length()").value(2));
    }

    @Test
    void sumsOwnedPortfoliosAndCashAndMarksMissingValuationsWithoutUsingCost() throws Exception {
        var start = today.minusDays(2);
        var first = portfolio(owner, "Primera");
        var second = portfolio(owner, "Segunda");
        buy(first, start, "100", true);
        buy(second, start, "300", true);
        buy(first, today, "900", false);
        buy(portfolio(other, "Ajena"), start, "800", true);
        account(owner, today.minusDays(1), "BANK", "EUR", "500");

        mvc.perform(get("/api/wealth").with(user(owner.getEmail())).header("X-Portfolio-Id", second.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.currencies[0].investments").value(800))
                .andExpect(jsonPath("$.currencies[0].knownTotal").value(1300))
                .andExpect(jsonPath("$.currencies[0].unvaluedPositions").value(1))
                .andExpect(jsonPath("$.currencies[0].portfolios.length()").value(2))
                .andExpect(jsonPath("$.currencies[0].history[0].missingAccounts").value(1))
                .andExpect(jsonPath("$.currencies[0].history[0].total").value(nullValue()))
                .andExpect(jsonPath("$.currencies[0].history[1].total").value(900))
                .andExpect(jsonPath("$.currencies[0].history[2].total").value(nullValue()));
    }

    @Test
    void rejectsForeignAccountInBatchAndRequiresCsrfAndValidAmounts() throws Exception {
        long own = account(owner, today, "BANK", "EUR", "20");
        long foreign = account(other, today, "BANK", "EUR", "80");
        String batch = """
                {"date":"%s","balances":[{"accountId":%d,"amount":"1"},{"accountId":%d,"amount":"2"}]}
                """.formatted(today, own, foreign);
        mvc.perform(put("/api/wealth/balances").with(user(owner.getEmail()))
                .contentType(MediaType.APPLICATION_JSON).content(batch)).andExpect(status().isForbidden());
        mvc.perform(put("/api/wealth/balances").with(user(owner.getEmail())).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(batch)).andExpect(status().isNotFound());
        mvc.perform(get("/api/wealth/accounts").with(user(owner.getEmail())))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].history[0].amount").value(20));
        mvc.perform(post("/api/wealth/accounts").with(user(owner.getEmail())).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(accountPayload(today, "BANK", "EUR", "1.001")))
                .andExpect(status().isBadRequest());
    }

    private long account(AppUser user, LocalDate date, String kind, String currency, String amount) throws Exception {
        var response = mvc.perform(post("/api/wealth/accounts").with(user(user.getEmail())).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(accountPayload(date, kind, currency, amount)))
                .andExpect(status().isCreated()).andReturn().getResponse();
        return mapper.readTree(response.getContentAsByteArray()).path("id").asLong();
    }

    private String accountPayload(LocalDate date, String kind, String currency, String amount) {
        return """
                {"name":"Cuenta","institution":"Entidad","date":"%s","kind":"%s","currency":"%s","amount":"%s"}
                """.formatted(date, kind, currency, amount);
    }

    private AppUser createUser() {
        var user = new AppUser();
        user.setEmail(UUID.randomUUID() + "@example.test");
        user.setDisplayName("Patrimonio");
        user.setPasswordHash("test-hash");
        return users.save(user);
    }

    private Portfolio portfolio(AppUser user, String name) {
        var portfolio = new Portfolio();
        portfolio.setOwner(user);
        portfolio.setName(name);
        return portfolios.save(portfolio);
    }

    private void buy(Portfolio portfolio, LocalDate date, String amount, boolean quoted) {
        var asset = new Asset();
        asset.setPortfolio(portfolio);
        asset.setName("Fondo");
        asset.setCurrency("EUR");
        asset.setPlatform("Bróker");
        asset.setAssetType(AssetType.FUND);
        if (quoted) {
            String symbol = ("TEST-" + UUID.randomUUID()).toUpperCase(Locale.ROOT);
            asset.setMarketSymbol(symbol);
            prices.save(new MarketDailyPrice(symbol, date, "EUR", new BigDecimal("100"), LocalDateTime.now()));
            prices.save(new MarketDailyPrice(symbol, today, "EUR", new BigDecimal("200"), LocalDateTime.now()));
        }
        asset = assets.save(asset);
        var trade = new InvestmentTransaction();
        trade.setAsset(asset);
        trade.setType(TransactionType.BUY);
        trade.setQuantity(BigDecimal.ONE);
        trade.setUnitPrice(new BigDecimal(amount));
        trade.setTotalAmount(new BigDecimal(amount));
        trade.setDate(date);
        trade.setTime(LocalTime.NOON);
        trades.save(trade);
    }
}
