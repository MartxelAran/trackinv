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

@SpringBootTest(properties = {"trackinv.mail.from=no-reply@example.test", "trackinv.security.mfa-encryption-key=test-only-mfa-encryption-key-at-least-32-characters"})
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
    @Autowired TotpService totp;
    @Autowired EmailVerificationService verification;
    @Autowired MfaService mfa;
    @org.springframework.test.context.bean.override.mockito.MockitoBean org.springframework.mail.javamail.JavaMailSender mail;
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
        for (String action : List.of("login", "register", "setup", "verify-email", "resend-verification", "mfa", "security")) ids.add(AuthThrottleService.key(action + "-ip", ip));
        for (String action : List.of("mfa", "security")) ids.add(AuthThrottleService.key(action + "-account", owner.getId().toString()));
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
        String registrationPassword = "aB3!".repeat(3);
        long assetCount = assets.count();
        mvc.perform(registration(registrationPassword)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.email").value(email)).andExpect(jsonPath("$.displayName").value("New investor"))
                .andExpect(jsonPath("$.passwordHash").doesNotExist());
        var user = users.findByEmail(email).orElseThrow();
        assertThat(passwords.matches(registrationPassword, user.getPasswordHash())).isTrue();
        var owned = portfolios.findByOwnerIdOrderByCreatedAtAscIdAsc(user.getId());
        assertThat(owned).hasSize(1);
        assertThat(owned.getFirst().getId()).isNotEqualTo(privatePortfolio.getId());
        assertThat(assets.count()).isEqualTo(assetCount);
        mvc.perform(get("/api/auth/me")).andExpect(status().isUnauthorized());
        assertThat(user.isEmailVerified()).isFalse();
        login(email, registrationPassword).andExpect(status().isUnauthorized());
        var sent = org.mockito.ArgumentCaptor.forClass(org.springframework.mail.SimpleMailMessage.class);
        org.mockito.Mockito.verify(mail).send(sent.capture());
        String token = sent.getValue().getText().split("#token=")[1].split("\\s")[0];
        assertThat(user.getVerificationTokenHash()).doesNotContain(token);
        mvc.perform(post("/api/auth/verify-email").with(fromTestIp()).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\":\"" + token + "\"}")).andExpect(status().isNoContent());
        var session = (MockHttpSession) login(email, registrationPassword).andExpect(status().isNoContent()).andReturn().getRequest().getSession(false);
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
        mvc.perform(registration("aB3!".repeat(2) + "aB3")).andExpect(status().isBadRequest());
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

    private ResultActions jsonPost(String path, MockHttpSession session, String json) throws Exception {
        var request = post("/api/auth/" + path).with(fromTestIp()).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(json);
        if (session != null) request.session(session);
        return mvc.perform(request);
    }
    private String latestEmailToken() {
        var sent = org.mockito.ArgumentCaptor.forClass(org.springframework.mail.SimpleMailMessage.class);
        org.mockito.Mockito.verify(mail, org.mockito.Mockito.atLeastOnce()).send(sent.capture());
        return sent.getAllValues().getLast().getText().split("#token=")[1].split("\\s")[0];
    }
    private List<String> activateMfa(MockHttpSession session) throws Exception {
        var enrollment = jsonPost("mfa/enroll", session, "{\"password\":\"" + PASSWORD + "\"}").andExpect(status().isOk()).andReturn();
        String secret = com.jayway.jsonpath.JsonPath.read(enrollment.getResponse().getContentAsString(), "$.secret");
        String code = totp.code(secret, java.time.Instant.now().getEpochSecond() / 30, 6);
        var enabled = jsonPost("mfa/enable", session, "{\"code\":\"" + code + "\"}").andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store")).andReturn();
        assertThat(owner.getMfaSecret()).isNotEqualTo(secret);
        return com.jayway.jsonpath.JsonPath.read(enabled.getResponse().getContentAsString(), "$.codes");
    }
    private MockHttpSession passwordChallenge() throws Exception {
        var result = login(owner.getEmail(), PASSWORD).andExpect(status().isAccepted())
                .andExpect(jsonPath("$.secondFactorRequired").value(true)).andReturn();
        var session = (MockHttpSession) result.getRequest().getSession(false);
        assertThat(session.getAttribute("SPRING_SECURITY_CONTEXT")).isNull();
        assertThat(session.getAttribute(AuthSessionPolicy.AUTHENTICATED_AT)).isNull();
        return session;
    }

    @Test void emailLinkExpiresAndCanBeUsedOnlyOnce() throws Exception {
        owner.setEmailVerified(false); verification.issue(owner); users.flush();
        String token = latestEmailToken();
        owner.setVerificationExpiresAt(java.time.Instant.now().minusSeconds(1)); users.flush();
        jsonPost("verify-email", null, "{\"token\":\"" + token + "\"}").andExpect(status().isBadRequest());
        owner.setVerificationExpiresAt(java.time.Instant.now().plusSeconds(60)); users.flush();
        jsonPost("verify-email", null, "{\"token\":\"" + token + "\"}").andExpect(status().isNoContent());
        assertThat(owner.isEmailVerified()).isTrue();
        assertThat(owner.getVerificationTokenHash()).isNull();
        jsonPost("verify-email", null, "{\"token\":\"" + token + "\"}").andExpect(status().isBadRequest());
    }

    @Test void resendIsGenericAndRotatesOnlyPendingTokensAfterTheCooldown() throws Exception {
        owner.setEmailVerified(false); verification.issue(owner); users.flush();
        String old = latestEmailToken();
        jsonPost("resend-verification", null, "{\"email\":\"absent-" + email + "\"}").andExpect(status().isNoContent());
        jsonPost("resend-verification", null, "{\"email\":\"" + owner.getEmail() + "\"}").andExpect(status().isNoContent());
        org.mockito.Mockito.verify(mail, org.mockito.Mockito.times(1)).send(org.mockito.ArgumentMatchers.any(org.springframework.mail.SimpleMailMessage.class));
        owner.setVerificationSentAt(java.time.Instant.now().minusSeconds(61)); users.flush();
        jsonPost("resend-verification", null, "{\"email\":\"" + owner.getEmail() + "\"}").andExpect(status().isNoContent());
        String fresh = latestEmailToken(); assertThat(fresh).isNotEqualTo(old);
        jsonPost("verify-email", null, "{\"token\":\"" + old + "\"}").andExpect(status().isBadRequest());
        jsonPost("verify-email", null, "{\"token\":\"" + fresh + "\"}").andExpect(status().isNoContent());
    }

    @Test void mfaActivationRequiresPasswordAndConfirmedCodeAndRevokesOtherSessions() throws Exception {
        var current = loginOwner(); var other = loginOwner();
        jsonPost("mfa/enroll", current, "{\"password\":\"wrong\"}").andExpect(status().isBadRequest());
        assertThat(owner.getMfaSecret()).isNull();
        var codes = activateMfa(current); assertThat(codes).hasSize(10).doesNotHaveDuplicates();
        for (String code : codes) assertThat(owner.getRecoveryCodeHashes()).doesNotContain(code);
        mvc.perform(get("/api/auth/me").session(current)).andExpect(status().isOk());
        mvc.perform(get("/api/auth/me").session(other)).andExpect(status().isUnauthorized());
        jsonPost("mfa/enroll", current, "{\"password\":\"" + PASSWORD + "\"}").andExpect(status().isConflict());
    }

    @Test void passwordAloneCannotReadOrWriteAndRecoveryCodeWorksOnlyOnce() throws Exception {
        var codes = activateMfa(loginOwner());
        var pending = passwordChallenge(); String oldId = pending.getId();
        mvc.perform(get("/api/portfolios").session(pending)).andExpect(status().isUnauthorized());
        jsonPost("mfa/disable", pending, "{\"password\":\"" + PASSWORD + "\",\"code\":\"" + codes.getFirst() + "\"}").andExpect(status().isUnauthorized());
        jsonPost("mfa/challenge", pending, "{\"code\":\"invalid\"}").andExpect(status().isBadRequest());
        jsonPost("mfa/challenge", pending, "{\"code\":\"" + codes.getFirst() + "\"}").andExpect(status().isNoContent());
        assertThat(pending.getId()).isNotEqualTo(oldId);
        assertThat(pending.getMaxInactiveInterval()).isEqualTo(1800);
        mvc.perform(get("/api/auth/me").session(pending)).andExpect(status().isOk());
        assertThat(mfa.status(owner).recoveryCodesRemaining()).isEqualTo(9);
        var second = passwordChallenge();
        jsonPost("mfa/challenge", second, "{\"code\":\"" + codes.getFirst() + "\"}").andExpect(status().isBadRequest());
    }

    @Test void loginAcceptsFreshTotpAndRejectsItsReplay() throws Exception {
        activateMfa(loginOwner());
        // Simulate waiting for the next authenticator step after enrollment confirmation.
        owner.setLastTotpStep(java.time.Instant.now().getEpochSecond() / 30 - 2); users.flush();
        String code = totp.code(totp.decrypt(owner.getMfaSecret()), java.time.Instant.now().getEpochSecond() / 30, 6);
        jsonPost("mfa/challenge", passwordChallenge(), "{\"code\":\"" + code + "\"}").andExpect(status().isNoContent());
        jsonPost("mfa/challenge", passwordChallenge(), "{\"code\":\"" + code + "\"}").andExpect(status().isBadRequest());
    }

    @Test void challengeRequiresCsrfAndThePasswordStageAndHasPersistentAccountLimits() throws Exception {
        var codes = activateMfa(loginOwner());
        jsonPost("mfa/challenge", null, "{\"code\":\"" + codes.getFirst() + "\"}").andExpect(status().isUnauthorized());
        var pending = passwordChallenge();
        mvc.perform(post("/api/auth/mfa/challenge").session(pending).with(fromTestIp()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"code\":\"invalid\"}")).andExpect(status().isForbidden());
        for (int i = 0; i < 5; i++) jsonPost("mfa/challenge", pending, "{\"code\":\"invalid\"}").andExpect(status().isBadRequest());
        jsonPost("mfa/challenge", pending, "{\"code\":\"" + codes.getFirst() + "\"}")
                .andExpect(status().isTooManyRequests()).andExpect(header().exists("Retry-After"));
        assertThat(mfa.status(owner).recoveryCodesRemaining()).isEqualTo(10);
    }

    @Test void enrollmentExpiresWithoutEnablingMfa() throws Exception {
        var session = loginOwner();
        jsonPost("mfa/enroll", session, "{\"password\":\"" + PASSWORD + "\"}").andExpect(status().isOk());
        jsonPost("mfa/enable", session, "{\"code\":\"invalid\"}").andExpect(status().isBadRequest());
        assertThat(owner.getMfaSecret()).isNull();
        owner.setPendingMfaExpiresAt(java.time.Instant.now().minusSeconds(1)); users.flush();
        jsonPost("mfa/enable", session, "{\"code\":\"123456\"}").andExpect(status().isBadRequest());
        assertThat(owner.getMfaSecret()).isNull();
    }

    @Test void regeneratingRecoveryCodesAndDisablingRequireBothFactors() throws Exception {
        var session = loginOwner(); var codes = activateMfa(session);
        jsonPost("mfa/disable", session, "{\"password\":\"wrong\",\"code\":\"" + codes.getFirst() + "\"}").andExpect(status().isBadRequest());
        var result = jsonPost("mfa/recovery-codes", session, "{\"password\":\"" + PASSWORD + "\",\"code\":\"" + codes.getFirst() + "\"}").andExpect(status().isOk()).andReturn();
        List<String> fresh = com.jayway.jsonpath.JsonPath.read(result.getResponse().getContentAsString(), "$.codes");
        assertThat(fresh).hasSize(10).doesNotContainAnyElementsOf(codes);
        jsonPost("mfa/disable", session, "{\"password\":\"" + PASSWORD + "\",\"code\":\"" + fresh.getFirst() + "\"}").andExpect(status().isNoContent());
        assertThat(owner.getMfaSecret()).isNull(); assertThat(owner.getRecoveryCodeHashes()).isNull();
        loginOwner();
    }

    @Test void expiredPasswordChallengeCannotCompleteEvenWithAValidRecoveryCode() throws Exception {
        var codes = activateMfa(loginOwner()); var pending = passwordChallenge();
        Object challenge = pending.getAttribute(LoginFlowService.PENDING);
        var constructor = challenge.getClass().getDeclaredConstructors()[0]; constructor.setAccessible(true);
        pending.setAttribute(LoginFlowService.PENDING, constructor.newInstance(owner.getId(), owner.getSecurityVersion(), 0L));
        jsonPost("mfa/challenge", pending, "{\"code\":\"" + codes.getFirst() + "\"}").andExpect(status().isUnauthorized());
        assertThat(pending.isInvalid()).isTrue();
        assertThat(mfa.status(owner).recoveryCodesRemaining()).isEqualTo(10);
    }
}
