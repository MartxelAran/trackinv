package com.trackinv.service;

import jakarta.servlet.http.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.convert.DurationStyle;
import org.springframework.stereotype.Service;
import java.time.*;

@Service
public class AuthSessionPolicy {
    public static final String AUTHENTICATED_AT="trackinv.authenticatedAt";
    private final Clock clock;
    private final Duration idle,absolute;
    public AuthSessionPolicy(Clock clock,@Value("${server.servlet.session.timeout:30m}") String idle,
                             @Value("${trackinv.security.absolute-session-timeout:8h}") String absolute) {
        this.clock=clock; this.idle=DurationStyle.detectAndParse(idle); this.absolute=DurationStyle.detectAndParse(absolute);
        if(this.idle.isNegative()||this.idle.isZero()||this.absolute.compareTo(this.idle)<0||this.idle.getSeconds()>Integer.MAX_VALUE) throw new IllegalArgumentException("Configuración de duración de sesiones no válida.");
    }
    public void authenticated(HttpServletRequest request) {
        var session=request.getSession(true); session.setAttribute(AUTHENTICATED_AT,clock.millis()); session.setMaxInactiveInterval(Math.toIntExact(idle.getSeconds()));
    }
    public boolean expired(HttpSession session) {
        Object value=session.getAttribute(AUTHENTICATED_AT);
        // A pre-upgrade session has an older creation time: this fallback can only shorten its lifetime.
        long started=value instanceof Long authenticatedAt?authenticatedAt:session.getCreationTime();
        return clock.millis()-started>=absolute.toMillis();
    }
    public long idleSeconds() { return idle.getSeconds(); }
    public long absoluteSeconds() { return absolute.getSeconds(); }
}
