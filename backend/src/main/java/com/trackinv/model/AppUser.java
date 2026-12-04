package com.trackinv.model;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "app_users")
public class AppUser {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false, unique = true, length = 254)
    private String email;
    @Column(nullable = false, length = 100)
    private String displayName;
    @Column(nullable = false, length = 100)
    private String passwordHash;
    @Column(nullable = false)
    private Instant createdAt = Instant.now();
    @Column(nullable = false, columnDefinition = "boolean default true")
    private boolean emailVerified = true;
    @Column(length = 64) private String verificationTokenHash;
    private Instant verificationExpiresAt;
    private Instant verificationSentAt;
    @Column(length = 255) private String mfaSecret;
    @Column(length = 255) private String pendingMfaSecret;
    private Instant pendingMfaExpiresAt;
    private Long lastTotpStep;
    @Column(length = 700) private String recoveryCodeHashes;
    @Column(nullable = false, columnDefinition = "bigint default 0")
    private long securityVersion;

    public Long getId() { return id; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public String getDisplayName() { return displayName; }
    public void setDisplayName(String displayName) { this.displayName = displayName; }
    public String getPasswordHash() { return passwordHash; }
    public boolean isEmailVerified() { return emailVerified; }
    public void setEmailVerified(boolean value) { emailVerified = value; }
    public String getVerificationTokenHash() { return verificationTokenHash; }
    public void setVerificationTokenHash(String value) { verificationTokenHash = value; }
    public Instant getVerificationExpiresAt() { return verificationExpiresAt; }
    public void setVerificationExpiresAt(Instant value) { verificationExpiresAt = value; }
    public Instant getVerificationSentAt() { return verificationSentAt; }
    public void setVerificationSentAt(Instant value) { verificationSentAt = value; }
    public String getMfaSecret() { return mfaSecret; }
    public void setMfaSecret(String value) { mfaSecret = value; }
    public String getPendingMfaSecret() { return pendingMfaSecret; }
    public void setPendingMfaSecret(String value) { pendingMfaSecret = value; }
    public Instant getPendingMfaExpiresAt() { return pendingMfaExpiresAt; }
    public void setPendingMfaExpiresAt(Instant value) { pendingMfaExpiresAt = value; }
    public Long getLastTotpStep() { return lastTotpStep; }
    public void setLastTotpStep(Long value) { lastTotpStep = value; }
    public String getRecoveryCodeHashes() { return recoveryCodeHashes; }
    public void setRecoveryCodeHashes(String value) { recoveryCodeHashes = value; }
    public long getSecurityVersion() { return securityVersion; }
    public void incrementSecurityVersion() { securityVersion++; }
    public void setPasswordHash(String passwordHash) { this.passwordHash = passwordHash; }
}
