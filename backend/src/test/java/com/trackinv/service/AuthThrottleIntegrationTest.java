package com.trackinv.service;

import com.trackinv.repository.AuthThrottleRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.PlatformTransactionManager;

import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
class AuthThrottleIntegrationTest {
    @Autowired AuthThrottleRepository buckets;
    @Autowired EntityManager entityManager;
    @Autowired PlatformTransactionManager transactions;
    private final Set<String> ids = new HashSet<>();
    private MutableClock clock;
    private AuthThrottleService throttle;
    private String email;

    @BeforeEach void setUp() {
        clock = new MutableClock();
        throttle = new AuthThrottleService(buckets, entityManager, clock, transactions);
        email = UUID.randomUUID() + "@example.test";
        ids.add(AuthThrottleService.key("login-account", email));
    }

    @AfterEach void cleanUp() { buckets.deleteAllById(ids); }

    private String address(String action) {
        String address = "test-" + UUID.randomUUID();
        ids.add(AuthThrottleService.key(action + "-ip", address));
        return address;
    }

    @Test void accountHasProgressiveWaitsAcrossAddressesAndNormalizedEmails() {
        for (int i = 0; i < 5; i++) assertThat(throttle.reserve("login", address("login"), email)).isZero();
        assertThat(throttle.reserve("login", address("login"), "  " + email.toUpperCase(Locale.ROOT) + " ")).isEqualTo(30);
        clock.advance(10);
        assertThat(throttle.reserve("login", address("login"), email)).isEqualTo(20);
        clock.advance(20);
        assertThat(throttle.reserve("login", address("login"), email)).isZero();
        assertThat(throttle.reserve("login", address("login"), email)).isEqualTo(60);
        clock.advance(900);
        assertThat(throttle.reserve("login", address("login"), email)).isZero();
    }

    @Test void ipQuotaSurvivesServiceRecreationAndSuccessfulLogins() {
        String ip = address("login");
        for (int i = 0; i < 30; i++) {
            assertThat(throttle.reserve("login", ip, email)).isZero();
            throttle.loginSucceeded(email);
        }
        var restarted = new AuthThrottleService(buckets, entityManager, clock, transactions);
        assertThat(restarted.reserve("login", ip, email)).isEqualTo(900);
        clock.advance(900);
        assertThat(restarted.reserve("login", ip, email)).isZero();
    }

    @Test void successfulLoginClearsOnlyItsAccountCounter() {
        String ip = address("login");
        for (int i = 0; i < 4; i++) throttle.reserve("login", ip, email);
        throttle.loginSucceeded(email);
        for (int i = 0; i < 5; i++) assertThat(throttle.reserve("login", ip, email)).isZero();
        assertThat(throttle.reserve("login", ip, email)).isEqualTo(30);
    }

    @Test void registrationAndSetupHaveSeparateBoundedIpWindows() {
        String ip = address("register");
        ids.add(AuthThrottleService.key("setup-ip", ip));
        for (int i = 0; i < 5; i++) {
            assertThat(throttle.reserve("register", ip, null)).isZero();
            assertThat(throttle.reserve("setup", ip, null)).isZero();
        }
        assertThat(throttle.reserve("register", ip, null)).isEqualTo(3600);
        assertThat(throttle.reserve("setup", ip, null)).isEqualTo(900);
        clock.advance(900);
        assertThat(throttle.reserve("register", ip, null)).isEqualTo(2700);
        assertThat(throttle.reserve("setup", ip, null)).isZero();
    }

    @Test void concurrentFirstAttemptsCannotBypassTheAccountQuota() throws Exception {
        String ip = address("login");
        try (var executor = Executors.newFixedThreadPool(4)) {
            var tasks = new ArrayList<Callable<Long>>();
            for (int i = 0; i < 12; i++) tasks.add(() -> throttle.reserve("login", ip, email));
            var results = executor.invokeAll(tasks);
            int allowed = 0;
            for (var result : results) if (result.get(10, TimeUnit.SECONDS) == 0) allowed++;
            assertThat(allowed).isEqualTo(5);
            assertThat(buckets.findById(AuthThrottleService.key("login-account", email)).orElseThrow().getAttempts()).isEqualTo(5);
        }
    }

    private static class MutableClock extends Clock {
        private Instant now = Instant.now().truncatedTo(java.time.temporal.ChronoUnit.MICROS);
        void advance(long seconds) { now = now.plusSeconds(seconds); }
        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return now; }
    }
}
