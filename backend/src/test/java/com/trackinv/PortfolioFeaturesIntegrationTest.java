package com.trackinv;

import com.trackinv.model.*;
import com.trackinv.repository.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import static org.assertj.core.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest @AutoConfigureMockMvc @Transactional
class PortfolioFeaturesIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired AppUserRepository users;
    @Autowired PortfolioRepository portfolios;
    @Autowired AssetRepository assets;
    @Autowired InvestmentTransactionRepository trades;
    @Autowired WatchlistItemRepository watches;
    @Autowired RecurringContributionRepository plans;
    @Autowired ContributionCompletionRepository completions;
    @Autowired BackupRestoreReceiptRepository receipts;
    AppUser alice,bob; Portfolio portfolio,foreign; Asset asset; InvestmentTransaction buy;
    @BeforeEach void setup() {
        alice=createUser(); bob=createUser(); portfolio=portfolio(alice); foreign=portfolio(bob);
        asset=new Asset(); asset.setPortfolio(portfolio); asset.setName("=FORMULA; Fondo"); asset.setPlatform("Broker A"); asset.setAssetType(AssetType.FUND); asset.setCurrency("EUR"); asset.setIdentifier("ISIN-TEST"); asset.setTargetWeight(new BigDecimal("100")); assets.save(asset);
        buy=new InvestmentTransaction(); buy.setAsset(asset); buy.setType(TransactionType.BUY); buy.setDate(LocalDate.of(2026,1,2)); buy.setTime(LocalTime.of(12,30)); buy.setQuantity(new BigDecimal("0.12345678")); buy.setUnitPrice(new BigDecimal("123456789012.12345678")); buy.setTotalAmount(new BigDecimal("123.45")); buy.setFees(new BigDecimal("0.12")); buy.setTaxes(new BigDecimal("0.01")); buy.setImportReference("a".repeat(64)); buy.setNotes("Original\ncon decimales y neto propio"); trades.save(buy);
        var plan=new RecurringContribution(); plan.setPortfolio(portfolio); plan.setName("Ahorro"); plan.setAmount(new BigDecimal("50")); plan.setCurrency("EUR"); plan.setStartDate(LocalDate.of(2026,1,1)); plan.setActive(false); plans.save(plan);
        var completion=new ContributionCompletion(); completion.setPlan(plan); completion.setTransaction(buy); completion.setMonth(LocalDate.of(2026,1,1)); completion.setDueDate(LocalDate.of(2026,1,2)); completion.setPlannedAmount(new BigDecimal("50")); completions.save(completion);
        var watch=new WatchlistItem(); watch.setPortfolio(portfolio); watch.setName("Seguimiento"); watch.setSymbol("SPY"); watch.setCurrency("USD"); watches.save(watch);
    }
    AppUser createUser() { var u=new AppUser(); u.setEmail(UUID.randomUUID()+"@example.test"); u.setDisplayName("Test"); u.setPasswordHash("test-hash"); return users.save(u); }
    Portfolio portfolio(AppUser owner) { var p=new Portfolio(); p.setOwner(owner); p.setName("Futuro"); p.setGoalAmount(new BigDecimal("1000")); p.setGoalCurrency("EUR"); p.setGoalDate(LocalDate.of(2030,1,1)); return portfolios.save(p); }
    byte[] export() throws Exception { return mvc.perform(get("/api/portfolio/backup").with(user(alice.getEmail())).header("X-Portfolio-Id",portfolio.getId())).andExpect(status().isOk()).andExpect(jsonPath("$.transactions[0].quantity").value("0.12345678")).andReturn().getResponse().getContentAsByteArray(); }
    MockMultipartFile file(byte[] bytes) { return new MockMultipartFile("file","copia.json","application/json",bytes); }
    String preview(byte[] bytes) throws Exception { return mapper.readTree(mvc.perform(multipart("/api/portfolio/backup/preview").file(file(bytes)).with(user(alice.getEmail())).with(csrf())).andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray()).path("digest").asText(); }
    @Test void roundTripPreservesExactFinancialHistoryPlansAndWatchlistAndIsIdempotent() throws Exception {
        byte[] bytes=export(); String digest=preview(bytes);
        var result=mapper.readTree(mvc.perform(multipart("/api/portfolio/backup/restore").file(file(bytes)).param("digest",digest).with(user(alice.getEmail())).with(csrf())).andExpect(status().isOk()).andExpect(jsonPath("$.alreadyRestored").value(false)).andReturn().getResponse().getContentAsByteArray());
        Long id=result.path("portfolioId").asLong(); assertThat(id).isNotEqualTo(portfolio.getId());
        var restored=trades.findAllWithAssetByPortfolioId(id).getFirst();
        assertThat(restored.getQuantity()).isEqualByComparingTo(buy.getQuantity()); assertThat(restored.getUnitPrice()).isEqualByComparingTo(buy.getUnitPrice()); assertThat(restored.getTotalAmount()).isEqualByComparingTo("123.45"); assertThat(restored.getNotes()).isEqualTo(buy.getNotes()); assertThat(restored.getTime()).isEqualTo(buy.getTime());
        assertThat(restored.getAsset().getTargetWeight()).isEqualByComparingTo("100"); assertThat(portfolios.findById(id).orElseThrow().getGoalAmount()).isEqualByComparingTo("1000");
        assertThat(plans.findByPortfolioIdOrderByIdAsc(id).getFirst().isActive()).isFalse(); assertThat(completions.findByPlanPortfolioId(id).getFirst().getTransaction().getId()).isEqualTo(restored.getId()); assertThat(watches.findByPortfolioIdOrderByCreatedAtDescIdDesc(id)).hasSize(1);
        mvc.perform(multipart("/api/portfolio/backup/restore").file(file(bytes)).param("digest",digest).with(user(alice.getEmail())).with(csrf())).andExpect(status().isOk()).andExpect(jsonPath("$.alreadyRestored").value(true)).andExpect(jsonPath("$.portfolioId").value(id));
        assertThat(portfolios.findByOwnerIdOrderByCreatedAtAscIdAsc(alice.getId())).hasSize(2); assertThat(trades.findAllWithAssetByPortfolioId(portfolio.getId())).hasSize(1); assertThat(trades.findAllWithAssetByPortfolioId(id)).hasSize(1);
    }
    @Test void corruptCopiesAndChangedDigestNeverWriteAnything() throws Exception {
        byte[] original=export(); String digest=preview(original); int before=portfolios.findByOwnerIdOrderByCreatedAtAscIdAsc(alice.getId()).size();
        var node=(ObjectNode)mapper.readTree(original); ((ObjectNode)node.path("transactions").get(0)).put("quantity","9999999999999999.0000000001");
        mvc.perform(multipart("/api/portfolio/backup/preview").file(file(mapper.writeValueAsBytes(node))).with(user(alice.getEmail())).with(csrf())).andExpect(status().isBadRequest());
        node=(ObjectNode)mapper.readTree(original); ((ObjectNode)node.path("transactions").get(0)).put("type","SELL");
        mvc.perform(multipart("/api/portfolio/backup/restore").file(file(mapper.writeValueAsBytes(node))).param("digest",digest).with(user(alice.getEmail())).with(csrf())).andExpect(status().isBadRequest());
        mvc.perform(multipart("/api/portfolio/backup/restore").file(file(original)).param("digest","b".repeat(64)).with(user(alice.getEmail())).with(csrf())).andExpect(status().isBadRequest());
        node=(ObjectNode)mapper.readTree(original); ((ObjectNode)node.path("transactions").get(0)).remove("totalAmountEstimated");
        mvc.perform(multipart("/api/portfolio/backup/preview").file(file(mapper.writeValueAsBytes(node))).with(user(alice.getEmail())).with(csrf())).andExpect(status().isBadRequest());
        assertThat(portfolios.findByOwnerIdOrderByCreatedAtAscIdAsc(alice.getId())).hasSize(before);
    }

    @Test
    void deletingARestoredPortfolioRemovesItsDataAndAllowsRestoringTheSameBackupAgain() throws Exception {
        byte[] backup = export();
        String digest = preview(backup);
        var restored = mapper.readTree(mvc.perform(multipart("/api/portfolio/backup/restore")
                        .file(file(backup)).param("digest", digest).with(user(alice.getEmail())).with(csrf()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray());
        long restoredId = restored.path("portfolioId").asLong();

        assertThat(assets.findAllByPortfolioId(restoredId)).hasSize(1);
        assertThat(trades.findAllWithAssetByPortfolioId(restoredId)).hasSize(1);
        assertThat(plans.findByPortfolioIdOrderByIdAsc(restoredId)).hasSize(1);
        assertThat(completions.findByPlanPortfolioId(restoredId)).hasSize(1);
        assertThat(watches.findByPortfolioIdOrderByCreatedAtDescIdDesc(restoredId)).hasSize(1);
        assertThat(receipts.findByOwnerIdAndDigest(alice.getId(), digest)).isPresent();

        mvc.perform(delete("/api/portfolios/" + restoredId).with(user(alice.getEmail())).with(csrf()))
                .andExpect(status().isNoContent());
        assertThat(portfolios.findById(restoredId)).isEmpty();
        assertThat(assets.findAllByPortfolioId(restoredId)).isEmpty();
        assertThat(trades.findAllWithAssetByPortfolioId(restoredId)).isEmpty();
        assertThat(plans.findByPortfolioIdOrderByIdAsc(restoredId)).isEmpty();
        assertThat(completions.findByPlanPortfolioId(restoredId)).isEmpty();
        assertThat(watches.findByPortfolioIdOrderByCreatedAtDescIdDesc(restoredId)).isEmpty();
        assertThat(receipts.findByOwnerIdAndDigest(alice.getId(), digest)).isEmpty();
        assertThat(trades.findAllWithAssetByPortfolioId(portfolio.getId())).hasSize(1);
        assertThat(completions.findByPlanPortfolioId(portfolio.getId())).hasSize(1);
        assertThat(watches.findByPortfolioIdOrderByCreatedAtDescIdDesc(portfolio.getId())).hasSize(1);

        mvc.perform(multipart("/api/portfolio/backup/restore").file(file(backup)).param("digest", digest)
                        .with(user(alice.getEmail())).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.alreadyRestored").value(false));
    }

    @Test
    void deletingTheLastPortfolioRequiresOwnershipAndCsrfAndAllowsCreatingAnother() throws Exception {
        long id = portfolio.getId();
        String endpoint = "/api/portfolios/" + id;
        mvc.perform(delete(endpoint).with(csrf())).andExpect(status().isUnauthorized());
        mvc.perform(delete(endpoint).with(user(alice.getEmail()))).andExpect(status().isForbidden());
        mvc.perform(delete(endpoint).with(user(bob.getEmail())).with(csrf())
                        .header("X-Portfolio-Id", id)).andExpect(status().isNotFound());
        assertThat(trades.findAllWithAssetByPortfolioId(id)).hasSize(1);

        mvc.perform(delete(endpoint).with(user(alice.getEmail())).with(csrf())).andExpect(status().isNoContent());
        mvc.perform(delete(endpoint).with(user(alice.getEmail())).with(csrf())).andExpect(status().isNotFound());
        mvc.perform(get("/api/portfolios").with(user(alice.getEmail())))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        mvc.perform(get("/api/assets").with(user(alice.getEmail())).header("X-Portfolio-Id", id))
                .andExpect(status().isNotFound());
        assertThat(portfolios.findById(foreign.getId())).isPresent();

        mvc.perform(post("/api/portfolios").with(user(alice.getEmail())).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.createObjectNode().put("name", "Nueva cartera").toString()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Nueva cartera"));
    }

    @Test void authenticationOwnershipAndCsrfProtectEveryNewResource() throws Exception {
        for(String path:List.of("/api/portfolio/evolution","/api/portfolio/backup","/api/watchlist")) {
            mvc.perform(get(path)).andExpect(status().isUnauthorized());
            mvc.perform(get(path).with(user(alice.getEmail())).header("X-Portfolio-Id",foreign.getId())).andExpect(status().isNotFound());
        }
        Long watch=watches.findByPortfolioIdOrderByCreatedAtDescIdDesc(portfolio.getId()).getFirst().getId();
        mvc.perform(delete("/api/watchlist/"+watch).with(user(bob.getEmail())).with(csrf()).header("X-Portfolio-Id",foreign.getId())).andExpect(status().isNotFound());
        mvc.perform(post("/api/watchlist/"+watch+"/history").with(user(bob.getEmail())).with(csrf()).header("X-Portfolio-Id",foreign.getId())).andExpect(status().isNotFound());
        mvc.perform(post("/api/watchlist").with(user(alice.getEmail())).header("X-Portfolio-Id",portfolio.getId()).contentType(MediaType.APPLICATION_JSON).content("{}" )).andExpect(status().isForbidden());
        mvc.perform(multipart("/api/portfolio/backup/restore").file(file(export())).param("digest","x").with(user(alice.getEmail()))).andExpect(status().isForbidden());
    }
    @Test void watchlistChangesDoNotCreateAssetsOrTransactionsAndRejectDuplicates() throws Exception {
        String input="{\"name\":\"Oro\",\"symbol\":\"xau/eur\",\"currency\":\"EUR\",\"notes\":\"Para observar\"}";
        mvc.perform(post("/api/watchlist").with(user(alice.getEmail())).with(csrf()).header("X-Portfolio-Id",portfolio.getId()).contentType(MediaType.APPLICATION_JSON).content(input)).andExpect(status().isCreated()).andExpect(jsonPath("$.symbol").value("XAU/EUR"));
        mvc.perform(post("/api/watchlist").with(user(alice.getEmail())).with(csrf()).header("X-Portfolio-Id",portfolio.getId()).contentType(MediaType.APPLICATION_JSON).content(input)).andExpect(status().isConflict());
        assertThat(assets.findAllByPortfolioId(portfolio.getId())).hasSize(1); assertThat(trades.findAllWithAssetByPortfolioId(portfolio.getId())).hasSize(1);
    }

    @Test
    void tradeRepublicPreviewAndImportUseTheActivePortfolioAndSkipReuploads() throws Exception {
        String csv = """
                datetime,date,account_type,category,type,asset_class,name,symbol,shares,price,amount,fee,tax,currency,transaction_id
                "2026-04-10T10:00:00Z",2026-04-10,DEFAULT,TRADING,BUY,STOCK,"Example, Inc.",TEST-STOCK,0.5,50,-25,-1,,EUR,stock-buy
                "2026-04-11T10:00:00Z",2026-04-11,DEFAULT,TRADING,BUY,CRYPTO,Example Coin,TEST-COIN,2,10,-20,,,EUR,crypto-buy
                "2026-04-12T10:00:00Z",2026-04-12,DEFAULT,CASH,CUSTOMER_INBOUND,,,,,,100,,,EUR,cash-transfer
                """;
        var file = new MockMultipartFile("file", "trade-republic.csv", "text/csv",
                csv.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        String endpoint = "/api/imports/trade-republic/purchases";

        mvc.perform(multipart(endpoint + "/preview").file(file).with(user(alice.getEmail())).with(csrf())
                        .header("X-Portfolio-Id", portfolio.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.importableRows").value(2))
                .andExpect(jsonPath("$.rows[0].assetType").value("STOCK"))
                .andExpect(jsonPath("$.rows[1].assetType").value("CRYPTO"));
        assertThat(trades.findAllWithAssetByPortfolioId(portfolio.getId())).hasSize(1);

        mvc.perform(multipart(endpoint).file(file).with(user(alice.getEmail())).with(csrf())
                        .header("X-Portfolio-Id", portfolio.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.importedRows").value(2))
                .andExpect(jsonPath("$.createdAssets").value(2));
        mvc.perform(multipart("/api/imports/trade-republic/btc-gold").file(file).with(user(alice.getEmail())).with(csrf())
                        .header("X-Portfolio-Id", portfolio.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.importedRows").value(0));
        assertThat(trades.findAllWithAssetByPortfolioId(portfolio.getId())).hasSize(3)
                .filteredOn(trade -> "TEST-STOCK".equals(trade.getAsset().getIdentifier()))
                .singleElement().satisfies(trade -> assertThat(trade.getTotalAmount()).isEqualByComparingTo("26"));
        assertThat(trades.findAllWithAssetByPortfolioId(foreign.getId())).isEmpty();
    }

    @Test void csvIsUtf8EscapesCellsAndProtectsAgainstSpreadsheetFormulas() throws Exception {
        String csv=mvc.perform(get("/api/portfolio/backup/assets.csv").with(user(alice.getEmail())).header("X-Portfolio-Id",portfolio.getId())).andExpect(status().isOk()).andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        assertThat(csv).startsWith("\uFEFF").contains("\"'=FORMULA; Fondo\"");
        String operations=mvc.perform(get("/api/portfolio/backup/transactions.csv").with(user(alice.getEmail())).header("X-Portfolio-Id",portfolio.getId())).andExpect(status().isOk()).andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        assertThat(operations).contains("\"0.12345678\"","\"123456789012.12345678\"","\"123.45\"");
    }
}
