package com.trackinv.service;

import com.trackinv.dto.AccountSecurityDto.*;
import com.trackinv.model.AppUser;
import com.trackinv.repository.AppUserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class MfaService {
    private final AppUserRepository users;
    private final PasswordEncoder passwords;
    private final TotpService totp;
    private final Clock clock;

    public MfaService(AppUserRepository users, PasswordEncoder passwords, TotpService totp, Clock clock) {
        this.users = users; this.passwords = passwords; this.totp = totp; this.clock = clock;
    }
    public Status status(AppUser user) {
        return new Status(user.isEmailVerified(), user.getMfaSecret() != null, totp.available(), hashes(user).size());
    }
    @Transactional
    public Enrollment start(Long id, String password) {
        requireAvailable();
        var user = locked(id); password(user, password);
        if (user.getMfaSecret() != null) throw new ResponseStatusException(HttpStatus.CONFLICT, "El segundo factor ya está activado.");
        String secret = totp.newSecret();
        user.setPendingMfaSecret(totp.encrypt(secret)); user.setPendingMfaExpiresAt(clock.instant().plusSeconds(600));
        return new Enrollment(secret, "Trackinv", user.getEmail());
    }
    @Transactional
    public Recovery enable(Long id, String code) {
        requireAvailable(); var user = locked(id);
        if (user.getMfaSecret() != null || user.getPendingMfaSecret() == null || user.getPendingMfaExpiresAt() == null
                || !user.getPendingMfaExpiresAt().isAfter(clock.instant())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La configuración ha caducado. Inicia de nuevo la activación.");
        }
        long step = totp.match(totp.decrypt(user.getPendingMfaSecret()), code, null);
        if (step < 0) throw invalid();
        user.setMfaSecret(user.getPendingMfaSecret()); user.setPendingMfaSecret(null); user.setPendingMfaExpiresAt(null);
        user.setLastTotpStep(step); user.incrementSecurityVersion();
        return new Recovery(newCodes(user));
    }
    @Transactional
    public void disable(Long id, String password, String code) {
        var user = locked(id); password(user, password); factor(user, code);
        user.setMfaSecret(null); user.setPendingMfaSecret(null); user.setPendingMfaExpiresAt(null);
        user.setRecoveryCodeHashes(null); user.setLastTotpStep(null); user.incrementSecurityVersion();
    }
    @Transactional
    public Recovery regenerate(Long id, String password, String code) {
        var user = locked(id); password(user, password); factor(user, code); user.incrementSecurityVersion();
        return new Recovery(newCodes(user));
    }
    @Transactional
    public AppUser authenticate(Long id, long version, String code) {
        var user = locked(id);
        if (!user.isEmailVerified() || user.getSecurityVersion() != version) throw invalid();
        factor(user, code);
        return user;
    }
    private void factor(AppUser user, String code) {
        if (user.getMfaSecret() == null) throw invalid();
        requireAvailable();
        long step = totp.match(totp.decrypt(user.getMfaSecret()), code, user.getLastTotpStep());
        if (step >= 0) { user.setLastTotpStep(step); return; }
        var remaining = hashes(user);
        if (!remaining.remove(TotpService.recoveryHash(code))) throw invalid();
        user.setRecoveryCodeHashes(String.join(",", remaining));
    }
    private String serialize(List<String> codes) { return codes.stream().map(TotpService::recoveryHash).collect(Collectors.joining(",")); }
    private List<String> newCodes(AppUser user) {
        List<String> codes = totp.recoveryCodes(); user.setRecoveryCodeHashes(serialize(codes)); return codes;
    }
    private List<String> hashes(AppUser user) {
        return user.getRecoveryCodeHashes() == null || user.getRecoveryCodeHashes().isEmpty()
                ? new ArrayList<>() : new ArrayList<>(Arrays.asList(user.getRecoveryCodeHashes().split(",")));
    }
    private void password(AppUser user, String password) {
        if (password.getBytes(StandardCharsets.UTF_8).length > 72 || !passwords.matches(password, user.getPasswordHash())) throw invalid();
    }
    private AppUser locked(Long id) { return users.lockById(id).orElseThrow(MfaService::invalid); }
    private void requireAvailable() {
        if (!totp.available()) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "El segundo factor no está configurado en esta instalación.");
    }
    private static ResponseStatusException invalid() { return new ResponseStatusException(HttpStatus.BAD_REQUEST, "Contraseña o código incorrectos. Si usas la app, espera al siguiente código."); }
}
