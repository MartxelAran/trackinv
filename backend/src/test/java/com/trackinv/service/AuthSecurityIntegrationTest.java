package com.trackinv.service;

import com.trackinv.model.*;
import com.trackinv.repository.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.*;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.*;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.util.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AuthSecurityIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired AppUserRepository users;
    @Autowired PortfolioRepository portfolios;
    @Autowired AssetRepository assets;
    @Autowired AuthThrottleRepository buckets;
    @Autowired PasswordEncoder passwords;
    @Autowired PlatformTransactionManager transactions;
    private String ip, email;
    private AppUser owner;
    private Portfolio privatePortfolio;
    private final Set<String> loginEmails = new HashSet<>();
    private static final String PASSWORD = "a-long-private-password";

    @BeforeEach void setUp() {
        String suffix = UUID.randomUUID().toString();
        ip = "test-" + suffix;
        email = "new-" + suffix + "@example.test";
        owner = new AppUser(); owner.setEmail("owner-" + suffix + "@example.test");
        owner.setDisplayName("Owner"); owner.setPasswordHash(passwords.encode(PASSWORD)); users.saveAndFlush(owner);
        privatePortfolio = new Portfolio(); privatePortfolio.setOwner(owner); privatePortfolio.setName("Existing private portfolio");
        portfolios.saveAndFlush(privatePortfolio);
    }

    @AfterEach void removeTestThrottleBuckets() {
        var ids = new ArrayList<String>();
        for (String action : List.of("login", "register", "setup")) ids.add(AuthThrottleService.key(action + "-ip", ip));
        for (String loginEmail : loginEmails) ids.add(AuthThrottleService.key("login-account", AuthThrottleService.normalize(loginEmail)));
        var tx = new TransactionTemplate(transactions);
        tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        tx.executeWithoutResult(status -> buckets.deleteAllById(ids));
    }

    private RequestPostProcessor fromTestIp() { return request -> { request.setRemoteAddr(ip); return request; }; }
    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder registration(String password) {
        return post("/api/auth/register").with(fromTestIp()).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"email":" %s ","displayName":" New investor ","password":"%s"}
                    """.formatted(email.toUpperCase(Locale.ROOT), password));
    }
    private ResultActions login(String loginEmail, String password) throws Exception {
        loginEmails.add(loginEmail);
        return mvc.perform(post("/api/auth/login").with(fromTestIp()).with(csrf())
                .param("username", loginEmail).param("password", password));
    }
    private MockHttpSession loginOwner() throws Exception {
        return (MockHttpSession) login(owner.getEmail(), PASSWORD).andExpect(status().isNoContent()).andReturn().getRequest().getSession(false);
    }

    @Test void registrationCreatesHashedAccountAndEmptyPrivatePortfolioWithNoAutomaticLogin() throws Exception {
        long assetCount = assets.count();
        mvc.perform(registration(PASSWORD)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.email").value(email)).andExpect(jsonPath("$.displayName").value("New investor"))
                .andExpect(jsonPath("$.passwordHash").doesNotExist());
        var user = users.findByEmail(email).orElseThrow();
        assertThat(passwords.matches(PASSWORD, user.getPasswordHash())).isTrue();
        var owned = portfolios.findByOwnerIdOrderByCreatedAtAscIdAsc(user.getId());
        assertThat(owned).hasSize(1);
        assertThat(owned.getFirst().getId()).isNotEqualTo(privatePortfolio.getId());
        assertThat(assets.count()).isEqualTo(assetCount);
        mvc.perform(get("/api/auth/me")).andExpect(status().isUnauthorized());
        var session = (MockHttpSession) login(email, PASSWORD).andExpect(status().isNoContent()).andReturn().getRequest().getSession(false);
        mvc.perform(get("/api/portfolios").session(session)).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1));
        mvc.perform(get("/api/assets").session(session).header("X-Portfolio-Id", owned.getFirst().getId()))
                .andExpect(status().isOk()).andExpect(content().json("[]"));
        mvc.perform(get("/api/assets").session(session).header("X-Portfolio-Id", privatePortfolio.getId()))
                .andExpect(status().isNotFound());
    }

    @Test void duplicateEmailDoesNotCreateAnotherUserOrPortfolio() throws Exception {
        mvc.perform(registration(PASSWORD)).andExpect(status().isCreated());
        long userCount = users.count(), portfolioCount = portfolios.count();
        mvc.perform(registration(PASSWORD)).andExpect(status().isConflict());
        assertThat(users.count()).isEqualTo(userCount);
        assertThat(portfolios.count()).isEqualTo(portfolioCount);
    }

    @Test void registrationRequiresCsrfStrongPasswordAndBoundedUtf8Bytes() throws Exception {
        mvc.perform(post("/api/auth/register").with(fromTestIp()).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
        mvc.perform(registration("too-short")).andExpect(status().isBadRequest());
        mvc.perform(registration("é".repeat(37))).andExpect(status().isBadRequest());
        mvc.perform(registration(PASSWORD).content("{\"email\":\"invalid\",\"displayName\":\" \",\"password\":\"" + PASSWORD + "\"}"))
                .andExpect(status().isBadRequest());
        assertThat(users.findByEmail(email)).isEmpty();
    }

    @Test void rateLimitedLoginReturnsRetryAfterAndNeverCreatesAuthenticatedSession() throws Exception {
        for (int i = 0; i < 5; i++) login(owner.getEmail(), "wrong-password").andExpect(status().isUnauthorized());
        var result = login(owner.getEmail(), PASSWORD).andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After")).andExpect(jsonPath("$.status").value(429)).andReturn();
        assertThat(Long.parseLong(result.getResponse().getHeader("Retry-After"))).isBetween(1L, 30L);
        assertThat(result.getRequest().getSession(false)).isNull();
    }

    @Test void csrfFailuresDoNotConsumeAuthenticationQuota() throws Exception {
        for (int i = 0; i < 6; i++) mvc.perform(post("/api/auth/login").with(fromTestIp())
                .param("username", owner.getEmail()).param("password", PASSWORD)).andExpect(status().isForbidden());
        login(owner.getEmail(), PASSWORD).andExpect(status().isNoContent());
    }

    @Test void registrationIpQuotaAppliesEvenToInvalidBodies() throws Exception {
        for (int i = 0; i < 5; i++) mvc.perform(registration("short")).andExpect(status().isBadRequest());
        mvc.perform(registration(PASSWORD)).andExpect(status().isTooManyRequests()).andExpect(header().exists("Retry-After"));
        assertThat(users.findByEmail(email)).isEmpty();
    }

    @Test void sessionHasIdleLimitAndAbsoluteDeadlineThatActivityCannotRenew() throws Exception {
        var session = loginOwner();
        assertThat(session.getMaxInactiveInterval()).isEqualTo(1800);
        assertThat(session.getAttribute(AuthSessionPolicy.AUTHENTICATED_AT)).isInstanceOf(Long.class);
        long started = System.currentTimeMillis() - Duration.ofHours(8).toMillis() + 60_000;
        session.setAttribute(AuthSessionPolicy.AUTHENTICATED_AT, started);
        mvc.perform(get("/api/auth/me").session(session)).andExpect(status().isOk());
        assertThat(session.getAttribute(AuthSessionPolicy.AUTHENTICATED_AT)).isEqualTo(started);
        session.setAttribute(AuthSessionPolicy.AUTHENTICATED_AT, started - 120_000);
        mvc.perform(get("/api/auth/me").session(session)).andExpect(status().isUnauthorized())
                .andExpect(cookie().maxAge("JSESSIONID", 0));
        assertThat(session.isInvalid()).isTrue();
    }

    @Test void expiredSessionStillAllowsPublicShellAndStatusExposesPolicy() throws Exception {
        var session = loginOwner();
        session.setAttribute(AuthSessionPolicy.AUTHENTICATED_AT, System.currentTimeMillis() - Duration.ofHours(9).toMillis());
        mvc.perform(get("/register").session(session)).andExpect(status().isOk()).andExpect(forwardedUrl("/index.html"));
        assertThat(session.isInvalid()).isTrue();
        mvc.perform(get("/api/auth/status")).andExpect(status().isOk())
                .andExpect(jsonPath("$.registrationEnabled").value(true)).andExpect(jsonPath("$.sessionIdleSeconds").value(1800))
                .andExpect(jsonPath("$.sessionAbsoluteSeconds").value(28800));
    }
}
