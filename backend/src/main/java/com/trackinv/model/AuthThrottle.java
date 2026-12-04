package com.trackinv.model;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name="auth_throttles", indexes=@Index(name="idx_auth_throttle_window",columnList="window_started_at"))
public class AuthThrottle {
    @Id @Column(length=64) private String id;
    @Column(nullable=false) private Instant windowStartedAt;
    @Column(nullable=false) private int attempts;
    private Instant blockedUntil;
    protected AuthThrottle() { }
    public AuthThrottle(String id,Instant now) { this.id=id; this.windowStartedAt=now; }
    public Instant getWindowStartedAt() { return windowStartedAt; }
    public int getAttempts() { return attempts; }
    public Instant getBlockedUntil() { return blockedUntil; }
    public void reset(Instant now) { windowStartedAt=now; attempts=0; blockedUntil=null; }
    public int increment() { return ++attempts; }
    public void setBlockedUntil(Instant until) { blockedUntil=until; }
}
