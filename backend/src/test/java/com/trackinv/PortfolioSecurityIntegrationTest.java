package com.trackinv;

import com.trackinv.model.*;
import com.trackinv.repository.*;
import com.trackinv.service.InversisTestFile;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class PortfolioSecurityIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired AppUserRepository users;
    @Autowired PortfolioRepository portfolios;
    @Autowired AssetRepository assets;
    @Autowired InvestmentTransactionRepository transactions;
    @Autowired PasswordEncoder passwords;
    @Autowired RecurringContributionRepository contributionPlans;
    @Autowired ContributionCompletionRepository contributionCompletions;
    private AppUser alice;
    private AppUser bob;
    private Portfolio longTerm;
    private Portfolio shortTerm;
    private Portfolio otherUser;
    private Asset ownedAsset;
    private Asset foreignAsset;
    private InvestmentTransaction foreignTransaction;
    private static final String PASSWORD = "test-password-12345";

    @BeforeEach
    void setUp() {
        String suffix = UUID.randomUUID().toString();
        alice = createUser("alice-" + suffix + "@example.test");
        bob = createUser("bob-" + suffix + "@example.test");
        longTerm = createPortfolio(alice, "Largo plazo");
        shortTerm = createPortfolio(alice, "Corto plazo");
        otherUser = createPortfolio(bob, "Privada de Bob");
        ownedAsset = createAsset(longTerm, "Activo de Alice");
        foreignAsset = createAsset(otherUser, "Activo privado de Bob");
        createBuy(ownedAsset);
        foreignTransaction = createBuy(foreignAsset);
    }

    @Test
    void anonymousRequestsCannotReadInvestmentData() throws Exception {
        mvc.perform(get("/api/assets")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/transactions")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/portfolios")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/portfolio/summary")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/portfolio/plan")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/contributions")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/market-data/status")).andExpect(status().isUnauthorized());
    }

    @Test
    void dueContributionCreatesOneVerifiedPurchaseAndClearsReminder() throws Exception {
        var today = LocalDate.now();
        var owner = user(alice.getEmail());
        var portfolio = longTerm.getId();
        String plan = """
                {"name":"Monthly","amount":"100","currency":"EUR","startDate":"%s","assetId":%d}
                """.formatted(today, ownedAsset.getId());
        mvc.perform(post("/api/contributions").with(owner).with(csrf()).header("X-Portfolio-Id", portfolio)
                .contentType(MediaType.APPLICATION_JSON).content(plan)).andExpect(status().isCreated());
        var id = contributionPlans.findByPortfolioIdOrderByIdAsc(portfolio).getFirst().getId();
        var endpoint = "/api/contributions/" + id + "/months/" + java.time.YearMonth.from(today) + "/purchase";
        String input = """
                {"assetId":%d,"date":"%s","time":"10:00","amount":"100","fees":"1","taxes":"2","quantity":"4"}
                """.formatted(ownedAsset.getId(), today);
        mvc.perform(get("/api/contributions/reminder").with(owner).header("X-Portfolio-Id", portfolio))
                .andExpect(jsonPath("$.count").value(1)).andExpect(jsonPath("$.oldestDueDate").value(today.toString()));
        mvc.perform(post(endpoint + "/preview").with(owner).with(csrf()).header("X-Portfolio-Id", portfolio)
                .contentType(MediaType.APPLICATION_JSON).content(input.replace("quantity", "unitPrice")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.quantity").value("24.25000000"));
        mvc.perform(post(endpoint).with(owner).with(csrf()).header("X-Portfolio-Id", portfolio)
                .contentType(MediaType.APPLICATION_JSON).content(input))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.unitPrice").value("24.25000000"));
        mvc.perform(get("/api/contributions/reminder").with(owner).header("X-Portfolio-Id", portfolio))
                .andExpect(jsonPath("$.count").value(0));
        mvc.perform(post(endpoint).with(owner).with(csrf()).header("X-Portfolio-Id", portfolio)
                .contentType(MediaType.APPLICATION_JSON).content(input)).andExpect(status().isConflict());
        assertThat(transactions.findAllByAssetPortfolioIdOrderByDateDescTimeDescIdDesc(portfolio)).hasSize(2);
    }

    @Test
    void deletingPlanRequiresOwnershipAndKeepsLinkedPurchases() throws Exception {
        var plan = new RecurringContribution();
        plan.setPortfolio(longTerm);
        plan.setName("Monthly");
        plan.setAmount(new BigDecimal("100"));
        plan.setCurrency("EUR");
        plan.setStartDate(LocalDate.of(2026, 1, 1));
        plan.setAsset(ownedAsset);
        contributionPlans.save(plan);
        var purchase = transactions.findAllByAssetPortfolioIdOrderByDateDescTimeDescIdDesc(longTerm.getId()).getFirst();
        var endpoint = "/api/contributions/" + plan.getId();
        mvc.perform(put(endpoint + "/months/2026-01").with(user(alice.getEmail())).with(csrf())
                .header("X-Portfolio-Id", longTerm.getId()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"transactionId\":" + purchase.getId() + "}")).andExpect(status().isNoContent());
        mvc.perform(delete(endpoint).with(user(bob.getEmail())).with(csrf()).header("X-Portfolio-Id", otherUser.getId()))
                .andExpect(status().isNotFound());
        assertThat(contributionCompletions.existsByTransactionId(purchase.getId())).isTrue();
        mvc.perform(delete(endpoint).with(user(alice.getEmail())).with(csrf()).header("X-Portfolio-Id", longTerm.getId()))
                .andExpect(status().isNoContent());
        contributionPlans.flush();
        assertThat(contributionPlans.existsById(plan.getId())).isFalse();
        assertThat(contributionCompletions.existsByTransactionId(purchase.getId())).isFalse();
        assertThat(transactions.existsById(purchase.getId())).isTrue();
        assertThat(assets.existsById(ownedAsset.getId())).isTrue();
        mvc.perform(get("/api/contributions/reminder").with(user(alice.getEmail())).header("X-Portfolio-Id", longTerm.getId()))
                .andExpect(jsonPath("$.count").value(0));
    }

    @Test
    void contributionLinksAreScopedAndDeletingPurchaseRestoresPendingOccurrence() throws Exception {
        mvc.perform(post("/api/contributions").with(user(alice.getEmail())).with(csrf())
                        .header("X-Portfolio-Id", longTerm.getId()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Monthly\",\"amount\":\"100\",\"currency\":\"EUR\",\"startDate\":\"2026-01-01\"}"))
                .andExpect(status().isCreated());
        var plan = contributionPlans.findByPortfolioIdOrderByIdAsc(longTerm.getId()).getFirst();
        Long purchaseId = transactions.findAllByAssetPortfolioIdOrderByDateDescTimeDescIdDesc(longTerm.getId()).getFirst().getId();
        String input = "{\"transactionId\":" + purchaseId + "}";
        String endpoint = "/api/contributions/" + plan.getId() + "/months/2026-01";
        mvc.perform(put(endpoint).with(user(bob.getEmail())).with(csrf()).header("X-Portfolio-Id", otherUser.getId())
                        .contentType(MediaType.APPLICATION_JSON).content(input)).andExpect(status().isNotFound());
        mvc.perform(put(endpoint).with(user(alice.getEmail())).with(csrf()).header("X-Portfolio-Id", longTerm.getId())
                        .contentType(MediaType.APPLICATION_JSON).content(input)).andExpect(status().isNoContent());
        mvc.perform(put(endpoint).with(user(alice.getEmail())).with(csrf()).header("X-Portfolio-Id", longTerm.getId())
                        .contentType(MediaType.APPLICATION_JSON).content(input)).andExpect(status().isNoContent());
        assertThat(contributionCompletions.findForMonth(longTerm.getId(), LocalDate.of(2026, 1, 1))).hasSize(1);
        mvc.perform(get("/api/contributions").param("month", "2026-01").with(user(alice.getEmail())).header("X-Portfolio-Id", longTerm.getId()))
                .andExpect(jsonPath("$.plans[0].status").value("COMPLETED"));
        mvc.perform(delete("/api/transactions/" + purchaseId).with(user(alice.getEmail())).with(csrf())
                        .header("X-Portfolio-Id", longTerm.getId())).andExpect(status().isNoContent());
        transactions.flush();
        assertThat(contributionCompletions.findForMonth(longTerm.getId(), LocalDate.of(2026, 1, 1))).isEmpty();
        mvc.perform(get("/api/contributions").param("month", "2026-01").with(user(alice.getEmail())).header("X-Portfolio-Id", longTerm.getId()))
                .andExpect(jsonPath("$.plans[0].status").value("OVERDUE"));
    }

    @Test
    void editingImportedMetadataPreservesReportedNetAndReferenceAndPreviewsWithoutSaving() throws Exception {
        var buy = transactions.findAllByAssetPortfolioIdOrderByDateDescTimeDescIdDesc(longTerm.getId()).getFirst();
        buy.setTotalAmount(new BigDecimal("100.02")); buy.setImportReference("test-" + UUID.randomUUID());
        transactions.saveAndFlush(buy);
        String originalReference = buy.getImportReference();
        String input = """
                {"assetId":%d,"type":"BUY","date":"2026-01-01","time":"00:00","quantity":"10.00000000","unitPrice":"10.00000000","fees":"0","taxes":"0","notes":"Corrección de notas"}
                """.formatted(ownedAsset.getId());
        mvc.perform(get("/api/transactions/" + buy.getId() + "/details").with(user(alice.getEmail())).header("X-Portfolio-Id", longTerm.getId()))
                .andExpect(jsonPath("$.transaction.totalAmount").value("100.02"));
        mvc.perform(post("/api/transactions/" + buy.getId() + "/preview").with(user(alice.getEmail())).with(csrf())
                        .header("X-Portfolio-Id", longTerm.getId()).contentType(MediaType.APPLICATION_JSON).content(input))
                .andExpect(status().isOk()).andExpect(jsonPath("$.after.totalAmount").value("100.02"))
                .andExpect(jsonPath("$.amountChanged").value(false));
        assertThat(buy.getNotes()).isNull();
        mvc.perform(put("/api/transactions/" + buy.getId()).with(user(alice.getEmail())).with(csrf())
                        .header("X-Portfolio-Id", longTerm.getId()).contentType(MediaType.APPLICATION_JSON).content(input))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalAmount").value(100.02));
        assertThat(buy.getImportReference()).isEqualTo(originalReference);
        assertThat(buy.getNotes()).isEqualTo("Corrección de notas");
        mvc.perform(get("/api/market-data/status").with(user(alice.getEmail())).header("X-Portfolio-Id", otherUser.getId()))
                .andExpect(status().isNotFound());
        mvc.perform(post("/api/market-data/status/" + foreignAsset.getId() + "/check").with(user(alice.getEmail())).with(csrf())
                        .header("X-Portfolio-Id", longTerm.getId())).andExpect(status().isNotFound());
    }

    @Test
    void economicUpdateUnlinksCompletionWithoutDeletingPurchase() throws Exception {
        var purchase = transactions.findAllByAssetPortfolioIdOrderByDateDescTimeDescIdDesc(longTerm.getId()).getFirst();
        var plan = new RecurringContribution(); plan.setPortfolio(longTerm); plan.setName("Ahorro"); plan.setCurrency("EUR");
        plan.setAmount(new BigDecimal("100")); plan.setStartDate(LocalDate.of(2026, 1, 1)); contributionPlans.saveAndFlush(plan);
        var completion = new ContributionCompletion(); completion.setPlan(plan); completion.setTransaction(purchase);
        completion.setMonth(LocalDate.of(2026, 1, 1)); completion.setDueDate(LocalDate.of(2026, 1, 1));
        completion.setPlannedAmount(new BigDecimal("100")); contributionCompletions.saveAndFlush(completion);
        long count = transactions.count();
        mvc.perform(put("/api/transactions/" + purchase.getId()).with(user(alice.getEmail())).with(csrf())
                        .header("X-Portfolio-Id", longTerm.getId()).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"assetId":%d,"type":"BUY","date":"2026-01-01","time":"00:00","quantity":"11","unitPrice":"10"}
                                """.formatted(ownedAsset.getId())))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalAmount").value(110));
        transactions.flush();
        assertThat(transactions.count()).isEqualTo(count);
        assertThat(contributionCompletions.findForMonth(longTerm.getId(), LocalDate.of(2026, 1, 1))).isEmpty();
    }

    @Test
    void planningGoalsPersistPerPortfolioAndRequireOwnershipAndCsrf() throws Exception {
        String input = """
                {"amount":"30000.00","date":"%s","currency":"EUR"}
                """.formatted(LocalDate.now().plusYears(2));
        mvc.perform(put("/api/portfolio/plan/goal").with(user(alice.getEmail()))
                        .header("X-Portfolio-Id", longTerm.getId()).contentType(MediaType.APPLICATION_JSON).content(input))
                .andExpect(status().isForbidden());
        mvc.perform(put("/api/portfolio/plan/goal").with(user(alice.getEmail())).with(csrf())
                        .header("X-Portfolio-Id", otherUser.getId()).contentType(MediaType.APPLICATION_JSON).content(input))
                .andExpect(status().isNotFound());
        mvc.perform(put("/api/portfolio/plan/goal").with(user(alice.getEmail())).with(csrf())
                        .header("X-Portfolio-Id", longTerm.getId()).contentType(MediaType.APPLICATION_JSON).content(input))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/portfolio/plan").with(user(alice.getEmail())).header("X-Portfolio-Id", longTerm.getId()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.goal.amount").value(30000))
                .andExpect(jsonPath("$.goal.netInvested").value(100));
        mvc.perform(get("/api/portfolio/plan").with(user(alice.getEmail())).header("X-Portfolio-Id", shortTerm.getId()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.goal.amount").isEmpty());
        mvc.perform(get("/api/portfolio/plan").with(user(alice.getEmail())).header("X-Portfolio-Id", otherUser.getId()))
                .andExpect(status().isNotFound());
    }

    @Test
    void allocationValidationIsScopedAndDoesNotChangeTransactions() throws Exception {
        String input = """
                {"currency":"EUR","weights":[{"assetId":%d,"percent":"100"}]}
                """.formatted(ownedAsset.getId());
        mvc.perform(put("/api/portfolio/plan/allocation").with(user(alice.getEmail())).with(csrf())
                        .header("X-Portfolio-Id", shortTerm.getId()).contentType(MediaType.APPLICATION_JSON).content(input))
                .andExpect(status().isBadRequest());
        mvc.perform(put("/api/portfolio/plan/allocation").with(user(alice.getEmail())).with(csrf())
                        .header("X-Portfolio-Id", longTerm.getId()).contentType(MediaType.APPLICATION_JSON)
                        .content(input.replace("\"100\"", "\"99.99\""))).andExpect(status().isBadRequest());
        mvc.perform(put("/api/portfolio/plan/allocation").with(user(alice.getEmail())).with(csrf())
                        .header("X-Portfolio-Id", longTerm.getId()).contentType(MediaType.APPLICATION_JSON)
                        .content(input.replace("\"100\"", "\"100.001\""))).andExpect(status().isBadRequest());
        mvc.perform(put("/api/portfolio/plan/allocation").with(user(alice.getEmail())).with(csrf())
                        .header("X-Portfolio-Id", longTerm.getId()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currency\":\"EUR\",\"weights\":[null]}")).andExpect(status().isBadRequest());
        long count = transactions.count();
        mvc.perform(put("/api/portfolio/plan/allocation").with(user(alice.getEmail())).with(csrf())
                        .header("X-Portfolio-Id", longTerm.getId()).contentType(MediaType.APPLICATION_JSON).content(input))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/portfolio/plan").with(user(alice.getEmail())).header("X-Portfolio-Id", longTerm.getId()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.allocations[0].rows[0].targetPercent").value(100))
                .andExpect(jsonPath("$.allocations[0].ready").value(false))
                .andExpect(jsonPath("$.allocations[0].rows[0].adjustment").isEmpty());
        assertThat(transactions.count()).isEqualTo(count);
    }

    @Test
    void onlyListsOwnPortfolios() throws Exception {
        mvc.perform(get("/api/portfolios").with(user(alice.getEmail())))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    void portfoliosOfSameUserRemainIndependent() throws Exception {
        mvc.perform(get("/api/assets").with(user(alice.getEmail())).header("X-Portfolio-Id", longTerm.getId()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(ownedAsset.getId()));
        mvc.perform(get("/api/assets").with(user(alice.getEmail())).header("X-Portfolio-Id", shortTerm.getId()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        mvc.perform(get("/api/transactions").with(user(alice.getEmail())).header("X-Portfolio-Id", shortTerm.getId()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void changingPortfolioHeaderCannotAccessAnotherUser() throws Exception {
        mvc.perform(get("/api/assets").with(user(alice.getEmail())).header("X-Portfolio-Id", otherUser.getId()))
                .andExpect(status().isNotFound());
    }

    @Test
    void directAssetAndTransactionIdsCannotCrossPortfolioBoundaries() throws Exception {
        mvc.perform(get("/api/assets/" + foreignAsset.getId()).with(user(alice.getEmail())).header("X-Portfolio-Id", longTerm.getId()))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/transactions/" + foreignTransaction.getId()).with(user(alice.getEmail())).header("X-Portfolio-Id", longTerm.getId()))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/market-data/assets/" + foreignAsset.getId() + "/history").with(user(alice.getEmail())).header("X-Portfolio-Id", longTerm.getId()))
                .andExpect(status().isNotFound());
    }

    @Test
    void cannotCreateTransactionUsingAssetFromAnotherPortfolio() throws Exception {
        mvc.perform(post("/api/transactions").with(user(alice.getEmail())).with(csrf())
                        .header("X-Portfolio-Id", shortTerm.getId()).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"assetId":%d,"type":"BUY","date":"2026-01-01","time":"12:00","quantity":"1","unitPrice":"10"}
                                """.formatted(ownedAsset.getId())))
                .andExpect(status().isNotFound());
    }

    @Test
    void cannotDeleteTransactionFromAnotherPortfolio() throws Exception {
        mvc.perform(delete("/api/transactions/" + foreignTransaction.getId()).with(user(alice.getEmail())).with(csrf())
                        .header("X-Portfolio-Id", longTerm.getId()))
                .andExpect(status().isNotFound());
        assertThat(transactions.existsById(foreignTransaction.getId())).isTrue();
    }

    @Test
    void summaryUsesOnlyActivePortfolio() throws Exception {
        mvc.perform(get("/api/portfolio/summary").with(user(alice.getEmail())).header("X-Portfolio-Id", longTerm.getId()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.positions.length()").value(1))
                .andExpect(jsonPath("$.positions[0].assetId").value(ownedAsset.getId()))
                .andExpect(jsonPath("$.totalsByCurrency[0].purchases").value(100));
        mvc.perform(get("/api/portfolio/summary").with(user(alice.getEmail())).header("X-Portfolio-Id", shortTerm.getId()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.positions.length()").value(0));
    }

    @Test
    void analysisUsesOnlyActivePortfolio() throws Exception {
        mvc.perform(get("/api/portfolio/analysis").with(user(alice.getEmail())).header("X-Portfolio-Id", longTerm.getId()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.positions.length()").value(1))
                .andExpect(jsonPath("$.positions[0].assetId").value(ownedAsset.getId()));
        mvc.perform(get("/api/portfolio/analysis").with(user(alice.getEmail())).header("X-Portfolio-Id", shortTerm.getId()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.positions.length()").value(0));
    }

    @Test
    void legacyImportDuplicateBelongsOnlyToItsPortfolio() throws Exception {
        ownedAsset.setIdentifier("TESTISIN"); ownedAsset.setPlatform("MyInvestor"); assets.saveAndFlush(ownedAsset);
        Asset second = createAsset(shortTerm, "Mismo fondo en otra cartera");
        second.setIdentifier("TESTISIN"); second.setPlatform("MyInvestor"); assets.saveAndFlush(second);
        byte[] csv = ("Fecha de la orden;ISIN;Importe estimado;Nº de participaciones;Estado\n"
                + "01/01/2026;TESTISIN;100,00 EUR;10;Finalizada\n").getBytes(StandardCharsets.UTF_8);
        String fileHash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(csv));
        String legacy = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest((fileHash + ":2").getBytes(StandardCharsets.UTF_8)));
        var old = transactions.findByAssetIdOrderByDateAscTimeAscIdAsc(ownedAsset.getId()).getFirst();
        old.setImportReference(legacy); transactions.saveAndFlush(old);
        var file = new MockMultipartFile("file", "orders.csv", "text/csv", csv);
        mvc.perform(multipart("/api/imports/myinvestor/orders/preview").file(file).with(user(alice.getEmail())).with(csrf())
                        .header("X-Portfolio-Id", longTerm.getId()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.rows[0].alreadyImported").value(true));
        mvc.perform(multipart("/api/imports/myinvestor/orders/preview").file(file).with(user(alice.getEmail())).with(csrf())
                        .header("X-Portfolio-Id", shortTerm.getId()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.importableRows").value(1));
        mvc.perform(multipart("/api/imports/myinvestor/orders").file(file).with(user(alice.getEmail())).with(csrf())
                        .header("X-Portfolio-Id", shortTerm.getId()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.importedRows").value(1));
        mvc.perform(multipart("/api/imports/myinvestor/orders/preview").file(file).with(user(alice.getEmail())).with(csrf())
                        .header("X-Portfolio-Id", shortTerm.getId()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.rows[0].alreadyImported").value(true));
    }

    @Test
    void inversisImportIsIdempotentAndScopedToEachPortfolio() throws Exception {
        var file = InversisTestFile.purchase("inversis-integration-" + UUID.randomUUID(), "49.80");
        mvc.perform(multipart("/api/imports/inversis/myinvestor/preview").file(file).with(user(alice.getEmail())).with(csrf())
                        .header("X-Portfolio-Id", longTerm.getId()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.readyRows").value(1));
        mvc.perform(multipart("/api/imports/inversis/myinvestor").file(file).with(user(alice.getEmail())).with(csrf())
                        .header("X-Portfolio-Id", longTerm.getId()))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.detail").value("Revisa las diferencias y confirma que los datos del archivo son correctos antes de importar."));
        mvc.perform(multipart("/api/imports/inversis/myinvestor").file(file).with(user(alice.getEmail())).with(csrf())
                        .param("acceptAmountDifferences", "true")
                        .header("X-Portfolio-Id", longTerm.getId()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.importedRows").value(1))
                .andExpect(jsonPath("$.createdAssets").value(1));
        mvc.perform(multipart("/api/imports/inversis/myinvestor").file(file).with(user(alice.getEmail())).with(csrf())
                        .header("X-Portfolio-Id", longTerm.getId()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.importedRows").value(0));
        mvc.perform(multipart("/api/imports/inversis/myinvestor").file(file).with(user(alice.getEmail())).with(csrf())
                        .param("acceptAmountDifferences", "true")
                        .header("X-Portfolio-Id", shortTerm.getId()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.importedRows").value(1));
        mvc.perform(get("/api/transactions").with(user(alice.getEmail())).header("X-Portfolio-Id", shortTerm.getId()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].totalAmount").value(49.80));
    }

    @Test
    void inversisCannotImportIntoAnotherUsersPortfolioAndRequiresCsrf() throws Exception {
        var file = InversisTestFile.purchase("inversis-security-test", "49.91");
        mvc.perform(multipart("/api/imports/inversis/myinvestor/preview").file(file).with(user(alice.getEmail())).with(csrf())
                        .header("X-Portfolio-Id", otherUser.getId()))
                .andExpect(status().isNotFound());
        mvc.perform(multipart("/api/imports/inversis/myinvestor").file(file).with(user(alice.getEmail()))
                        .header("X-Portfolio-Id", longTerm.getId()))
                .andExpect(status().isForbidden());
    }

    @Test
    void requiresPortfolioAndCsrfOnWrites() throws Exception {
        mvc.perform(get("/api/assets").with(user(alice.getEmail()))).andExpect(status().isBadRequest());
        mvc.perform(post("/api/portfolios").with(user(alice.getEmail())).contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Mi hijo\"}")).andExpect(status().isForbidden());
    }

    @Test
    void canCreatePortfolioButCannotEditOtherUsersPortfolio() throws Exception {
        mvc.perform(post("/api/portfolios").with(user(alice.getEmail())).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Para mi hijo\",\"description\":\"Ahorro familiar\"}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.name").value("Para mi hijo"));
        mvc.perform(put("/api/portfolios/" + otherUser.getId()).with(user(alice.getEmail())).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Acceso no autorizado\"}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void loginPersistsSessionAndLogoutEndsIt() throws Exception {
        var result = mvc.perform(post("/api/auth/login").with(csrf())
                        .param("username", alice.getEmail()).param("password", PASSWORD))
                .andExpect(status().isNoContent()).andReturn();
        MockHttpSession session = (MockHttpSession) result.getRequest().getSession(false);
        assertThat(session).isNotNull();
        mvc.perform(get("/api/auth/me").session(session)).andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(alice.getEmail()))
                .andExpect(jsonPath("$.passwordHash").doesNotExist());
        mvc.perform(post("/api/auth/logout").session(session).with(csrf())).andExpect(status().isNoContent());
        assertThat(session.isInvalid()).isTrue();
    }

    @Test
    void wrongPasswordDoesNotStartSession() throws Exception {
        mvc.perform(post("/api/auth/login").with(csrf()).param("username", alice.getEmail()).param("password", "wrong-password"))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.detail").value("Email o contraseña incorrectos."));
    }

    private AppUser createUser(String email) {
        AppUser user = new AppUser(); user.setEmail(email); user.setDisplayName("Test user");
        user.setPasswordHash(passwords.encode(PASSWORD)); return users.saveAndFlush(user);
    }
    private Portfolio createPortfolio(AppUser owner, String name) {
        Portfolio portfolio = new Portfolio(); portfolio.setOwner(owner); portfolio.setName(name);
        return portfolios.saveAndFlush(portfolio);
    }
    private Asset createAsset(Portfolio portfolio, String name) {
        Asset asset = new Asset(); asset.setPortfolio(portfolio); asset.setName(name); asset.setIdentifier("TEST");
        asset.setAssetType(AssetType.FUND); asset.setPlatform("Test platform"); asset.setCurrency("EUR");
        return assets.saveAndFlush(asset);
    }
    private InvestmentTransaction createBuy(Asset asset) {
        InvestmentTransaction transaction = new InvestmentTransaction(); transaction.setAsset(asset);
        transaction.setType(TransactionType.BUY); transaction.setDate(LocalDate.of(2026, 1, 1));
        transaction.setQuantity(BigDecimal.TEN); transaction.setUnitPrice(BigDecimal.TEN);
        transaction.setTotalAmount(new BigDecimal("100")); return transactions.saveAndFlush(transaction);
    }
}
