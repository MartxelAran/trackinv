package com.trackinv.service;

import com.trackinv.model.AuthThrottle;
import com.trackinv.repository.AuthThrottleRepository;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicLong;

@Service
public class AuthThrottleService {
    private static final Duration LOGIN_WINDOW = Duration.ofMinutes(15);
    private static final Duration REGISTRATION_WINDOW = Duration.ofHours(1);
    private final AuthThrottleRepository buckets;
    private final EntityManager entityManager;
    private final Clock clock;
    private final AtomicLong nextPrune = new AtomicLong();
    private final TransactionTemplate transaction;

    public AuthThrottleService(AuthThrottleRepository buckets, EntityManager entityManager,
                               Clock clock, PlatformTransactionManager manager) {
        this.buckets = buckets;
        this.entityManager = entityManager;
        this.clock = clock;
        transaction = new TransactionTemplate(manager);
        // Reservations must persist even when authentication or registration subsequently fails.
        transaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    /** Reserve before password hashing; locks also cover concurrent attempts for a nonexistent bucket. */
    public long reserve(String action, String address, String username) {
        Instant now = clock.instant();
        prune(now);
        return transaction.execute(status -> {
            boolean accountLimited = action.equals("login") || action.equals("mfa") || action.equals("security");
            int quota = accountLimited ? 30 : 5;
            Duration window = action.equals("register") || action.equals("resend-verification") ? REGISTRATION_WINDOW : LOGIN_WINDOW;
            long retry = consume(key(action + "-ip", address), now, quota, window, false);
            if (retry > 0 || !accountLimited) return retry;
            return consume(key(action + "-account", normalize(username)), now, 5, LOGIN_WINDOW, true);
        });
    }

    public void loginSucceeded(String username) {
        transaction.executeWithoutResult(status -> {
            String id = key("login-account", normalize(username));
            lock(id);
            buckets.findById(id).ifPresent(buckets::delete);
        });
    }

    private long consume(String id, Instant now, int quota, Duration window, boolean progressive) {
        lock(id);
        var bucket = buckets.findById(id).orElseGet(() -> new AuthThrottle(id, now));
        if (!bucket.getWindowStartedAt().plus(window).isAfter(now)) bucket.reset(now);
        if (bucket.getBlockedUntil() != null && bucket.getBlockedUntil().isAfter(now)) {
            return Math.max(1, (Duration.between(now, bucket.getBlockedUntil()).toMillis() + 999) / 1000);
        }
        int attempts = bucket.increment();
        if (attempts >= quota) {
            long seconds = Math.min(900, 30L << Math.min(attempts - quota, 5));
            bucket.setBlockedUntil(progressive ? now.plusSeconds(seconds) : bucket.getWindowStartedAt().plus(window));
        }
        buckets.save(bucket);
        return 0;
    }

    private void lock(String id) {
        long lockId = ByteBuffer.wrap(HexFormat.of().parseHex(id)).getLong();
        entityManager.createNativeQuery("select pg_advisory_xact_lock(:id)")
                .setParameter("id", lockId).getSingleResult();
    }

    private void prune(Instant now) {
        long next = nextPrune.get();
        if (now.toEpochMilli() >= next && nextPrune.compareAndSet(next, now.plusSeconds(600).toEpochMilli())) {
            // Separate transaction avoids holding cleanup row locks together with admission locks.
            transaction.executeWithoutResult(status -> buckets.deleteExpired(now.minus(Duration.ofDays(1))));
        }
    }

    static String normalize(String username) {
        return username == null ? "" : username.trim().toLowerCase(Locale.ROOT);
    }

    static String key(String scope, String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest((scope + ":" + value).getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }
}
