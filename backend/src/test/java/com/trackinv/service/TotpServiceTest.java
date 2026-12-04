package com.trackinv.service;

import org.junit.jupiter.api.Test;
import java.time.*;
import static org.assertj.core.api.Assertions.*;

class TotpServiceTest {
    private static final String SECRET = "GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ";
    private static final String KEY = "test-only-encryption-key-with-at-least-32-characters";
    private final Clock clock = Clock.fixed(Instant.ofEpochSecond(59), ZoneOffset.UTC);
    private final TotpService totp = new TotpService(clock, KEY);

    @Test void matchesAllSha1Rfc6238TestVectors() {
        long[] times = {59, 1111111109, 1111111111, 1234567890, 2000000000, 20000000000L};
        String[] expected = {"94287082", "07081804", "14050471", "89005924", "69279037", "65353130"};
        for (int i = 0; i < times.length; i++) assertThat(totp.code(SECRET, times[i] / 30, 8)).isEqualTo(expected[i]);
    }
    @Test void rejectsReplaysMalformedCodesAndCodesOutsideClockTolerance() {
        assertThat(totp.match(SECRET, "287082", null)).isEqualTo(1);
        assertThat(totp.match(SECRET, "287082", 1L)).isEqualTo(-1);
        assertThat(totp.match(SECRET, "123", null)).isEqualTo(-1);
        assertThat(totp.match(SECRET, totp.code(SECRET, 3, 6), null)).isEqualTo(-1);
    }
    @Test void encryptionUsesFreshAuthenticatedNoncesAndRejectsTamperingOrWrongKey() {
        String encrypted = totp.encrypt(SECRET);
        assertThat(encrypted).doesNotContain(SECRET).isNotEqualTo(totp.encrypt(SECRET));
        assertThat(totp.decrypt(encrypted)).isEqualTo(SECRET);
        var wrong = new TotpService(clock, KEY + "different");
        assertThatThrownBy(() -> wrong.decrypt(encrypted)).isInstanceOf(IllegalStateException.class);
        byte[] bytes = java.util.Base64.getDecoder().decode(encrypted); bytes[15] ^= 1;
        assertThatThrownBy(() -> totp.decrypt(java.util.Base64.getEncoder().encodeToString(bytes))).isInstanceOf(IllegalStateException.class);
    }
    @Test void recoveryCodesHave128BitsAndAreIndividuallyHashed() {
        var codes = totp.recoveryCodes();
        assertThat(codes).hasSize(10).doesNotHaveDuplicates();
        for (String code : codes) {
            assertThat(code).matches("[A-F0-9]{8}(-[A-F0-9]{8}){3}");
            assertThat(TotpService.recoveryHash(code)).hasSize(64).doesNotContain(code);
        }
        assertThat(totp.newSecret()).hasSize(32).matches("[A-Z2-7]+");
    }
    @Test void missingKeyCannotSilentlyDisableAnExistingFactor() {
        var unavailable = new TotpService(clock, "");
        assertThat(unavailable.available()).isFalse();
        assertThatThrownBy(() -> unavailable.decrypt(totp.encrypt(SECRET))).isInstanceOf(IllegalStateException.class);
    }
}
