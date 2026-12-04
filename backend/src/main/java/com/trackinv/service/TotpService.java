package com.trackinv.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.time.Clock;
import java.util.*;

/** RFC 6238: HMAC-SHA1, six digits, 30-second steps and one adjacent step of clock tolerance. */
@Service
public class TotpService {
    private static final String ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567";
    private final SecureRandom random = new SecureRandom();
    private final SecretKeySpec key;
    private final Clock clock;

    public TotpService(Clock clock, @Value("${trackinv.security.mfa-encryption-key:}") String secret) {
        this.clock = clock;
        if (!secret.isEmpty() && secret.length() < 32) throw new IllegalArgumentException("TRACKINV_MFA_ENCRYPTION_KEY debe tener al menos 32 caracteres aleatorios.");
        try { key = secret.isEmpty() ? null : new SecretKeySpec(MessageDigest.getInstance("SHA-256").digest(secret.getBytes(StandardCharsets.UTF_8)), "AES"); }
        catch (GeneralSecurityException exception) { throw new IllegalStateException(exception); }
    }
    public boolean available() { return key != null; }
    public String newSecret() {
        byte[] bytes = new byte[20]; random.nextBytes(bytes);
        StringBuilder text = new StringBuilder(); int buffer = 0, bits = 0;
        for (byte value : bytes) {
            buffer = (buffer << 8) | (value & 255); bits += 8;
            while (bits >= 5) { bits -= 5; text.append(ALPHABET.charAt((buffer >> bits) & 31)); }
        }
        return text.toString();
    }
    public String encrypt(String secret) {
        if (key == null) throw new IllegalStateException("El segundo factor no está configurado en el servidor.");
        try {
            byte[] nonce = new byte[12]; random.nextBytes(nonce);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(128, nonce));
            byte[] encrypted = cipher.doFinal(secret.getBytes(StandardCharsets.US_ASCII));
            return Base64.getEncoder().encodeToString(ByteBuffer.allocate(nonce.length + encrypted.length).put(nonce).put(encrypted).array());
        } catch (GeneralSecurityException exception) { throw new IllegalStateException("No se puede proteger el segundo factor.", exception); }
    }
    public String decrypt(String encrypted) {
        if (key == null) throw new IllegalStateException("El segundo factor no está configurado en el servidor.");
        try {
            byte[] bytes = Base64.getDecoder().decode(encrypted);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(128, Arrays.copyOf(bytes, 12)));
            return new String(cipher.doFinal(Arrays.copyOfRange(bytes, 12, bytes.length)), StandardCharsets.US_ASCII);
        } catch (GeneralSecurityException | IllegalArgumentException exception) { throw new IllegalStateException("No se puede leer el segundo factor.", exception); }
    }
    public long match(String secret, String code, Long lastUsed) {
        if (code == null || !code.matches("[0-9]{6}")) return -1;
        long step = clock.instant().getEpochSecond() / 30;
        for (long candidate = step - 1; candidate <= step + 1; candidate++) {
            if ((lastUsed == null || candidate > lastUsed) && MessageDigest.isEqual(code.getBytes(StandardCharsets.US_ASCII),
                    code(secret, candidate, 6).getBytes(StandardCharsets.US_ASCII))) return candidate;
        }
        return -1;
    }
    // Package visibility allows verification against the eight-digit RFC test vectors too.
    String code(String secret, long step, int digits) {
        try {
            byte[] decoded = new byte[secret.length() * 5 / 8]; int buffer = 0, bits = 0, index = 0;
            for (char c : secret.toCharArray()) {
                int value = ALPHABET.indexOf(c); if (value < 0) throw new IllegalArgumentException("Invalid Base32");
                buffer = (buffer << 5) | value; bits += 5;
                if (bits >= 8) { bits -= 8; decoded[index++] = (byte) (buffer >> bits); }
            }
            Mac mac = Mac.getInstance("HmacSHA1"); mac.init(new SecretKeySpec(decoded, "HmacSHA1"));
            byte[] hash = mac.doFinal(ByteBuffer.allocate(8).putLong(step).array());
            int offset = hash[hash.length - 1] & 15;
            int binary = ByteBuffer.wrap(hash, offset, 4).getInt() & 0x7fffffff;
            int modulus = digits == 8 ? 100_000_000 : 1_000_000;
            return String.format(Locale.ROOT, "%0" + digits + "d", binary % modulus);
        } catch (GeneralSecurityException exception) { throw new IllegalStateException(exception); }
    }
    public List<String> recoveryCodes() {
        var result = new ArrayList<String>();
        for (int i = 0; i < 10; i++) {
            byte[] bytes = new byte[16]; random.nextBytes(bytes);
            result.add(HexFormat.of().formatHex(bytes).toUpperCase(Locale.ROOT).replaceAll("(.{8})(?!$)", "$1-"));
        }
        return result;
    }
    static String recoveryHash(String code) { return AuthThrottleService.key("mfa-recovery", code.replace("-", "").replace(" ", "").toUpperCase(Locale.ROOT)); }
}
