package com.trackinv.service;

import com.trackinv.model.AppUser;
import com.trackinv.repository.AppUserRepository;
import jakarta.servlet.http.*;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import java.io.IOException;
import java.time.Clock;

@Service
public class LoginFlowService {
    public static final String PENDING = "trackinv.mfaPending";
    public static final String VERSION = "trackinv.securityVersion";
    private record Challenge(Long userId, long version, long expiresAt) implements java.io.Serializable { }
    private final AppUserRepository users;
    private final AuthThrottleService throttle;
    private final AuthSessionPolicy sessions;
    private final MfaService mfa;
    private final Clock clock;
    private final HttpSessionSecurityContextRepository contexts = new HttpSessionSecurityContextRepository();

    public LoginFlowService(AppUserRepository users, AuthThrottleService throttle, AuthSessionPolicy sessions, MfaService mfa, Clock clock) {
        this.users = users; this.throttle = throttle; this.sessions = sessions; this.mfa = mfa; this.clock = clock;
    }
    public void passwordAccepted(HttpServletRequest request, HttpServletResponse response, Authentication authentication) throws IOException {
        var user = users.findByEmail(authentication.getName()).orElseThrow();
        if (user.getMfaSecret() != null) {
            // Spring has already saved the password authentication: explicitly remove it before responding.
            var empty = SecurityContextHolder.createEmptyContext(); SecurityContextHolder.setContext(empty);
            contexts.saveContext(empty, request, response);
            var session = request.getSession(true);
            session.removeAttribute(AuthSessionPolicy.AUTHENTICATED_AT); session.removeAttribute(VERSION);
            session.setAttribute(PENDING, new Challenge(user.getId(), user.getSecurityVersion(), clock.millis() + 300_000));
            session.setMaxInactiveInterval(300);
            response.setStatus(202); response.setContentType("application/json;charset=UTF-8");
            response.setHeader("Cache-Control", "no-store");
            response.getWriter().write("{\"secondFactorRequired\":true}");
        } else complete(user, request, response);
    }
    public void secondFactor(String code, HttpServletRequest request, HttpServletResponse response) {
        var session = request.getSession(false);
        Object value = session == null ? null : session.getAttribute(PENDING);
        if (!(value instanceof Challenge challenge) || challenge.expiresAt() <= clock.millis()) {
            if (session != null) session.invalidate();
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "El acceso ha caducado. Introduce de nuevo email y contraseña.");
        }
        long retry = throttle.reserve("mfa", request.getRemoteAddr(), challenge.userId().toString());
        if (retry > 0) {
            response.setHeader("Retry-After", Long.toString(retry));
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Demasiados intentos. Espera " + retry + " segundos antes de volver a intentarlo.");
        }
        var user = mfa.authenticate(challenge.userId(), challenge.version(), code);
        request.changeSessionId();
        session.removeAttribute(PENDING);
        complete(user, request, response);
    }
    private void complete(AppUser user, HttpServletRequest request, HttpServletResponse response) {
        throttle.loginSucceeded(user.getEmail());
        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(user.getEmail(), null, AuthorityUtils.createAuthorityList("ROLE_USER")));
        sessions.authenticated(request);
        request.getSession().setAttribute(VERSION, user.getSecurityVersion());
        request.getSession().removeAttribute(PENDING);
        SecurityContextHolder.setContext(context); contexts.saveContext(context, request, response);
        response.setStatus(204);
    }
}
