package com.trackinv.controller;

import com.trackinv.dto.AccountSecurityDto.*;
import com.trackinv.service.*;
import jakarta.servlet.http.*;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/auth")
public class AccountSecurityController {
    private final EmailVerificationService email;
    private final MfaService mfa;
    private final CurrentUserService current;
    private final LoginFlowService login;
    private final AuthThrottleService throttle;

    public AccountSecurityController(EmailVerificationService email, MfaService mfa, CurrentUserService current,
                                     LoginFlowService login, AuthThrottleService throttle) {
        this.email = email; this.mfa = mfa; this.current = current; this.login = login; this.throttle = throttle;
    }
    @PostMapping("/verify-email") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void verify(@Valid @RequestBody Token input) { email.verify(input.token()); }
    @PostMapping("/resend-verification") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void resend(@Valid @RequestBody Email input) { email.resend(input.email()); }
    @PostMapping("/mfa/challenge")
    public void challenge(@Valid @RequestBody Code input, HttpServletRequest request, HttpServletResponse response) {
        login.secondFactor(input.code(), request, response);
    }
    @GetMapping("/security")
    public Status status(HttpServletResponse response) { response.setHeader("Cache-Control", "no-store"); return mfa.status(current.require()); }
    @PostMapping("/mfa/enroll")
    public Enrollment enroll(@Valid @RequestBody Password input, HttpServletRequest request, HttpServletResponse response) {
        long id = reserve(request, response); return mfa.start(id, input.password());
    }
    @PostMapping("/mfa/enable")
    public Recovery enable(@Valid @RequestBody Code input, HttpServletRequest request, HttpServletResponse response) {
        long id = reserve(request, response); var codes = mfa.enable(id, input.code()); syncVersion(request); return codes;
    }
    @PostMapping("/mfa/disable") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void disable(@Valid @RequestBody Change input, HttpServletRequest request, HttpServletResponse response) {
        long id = reserve(request, response); mfa.disable(id, input.password(), input.code()); syncVersion(request);
    }
    @PostMapping("/mfa/recovery-codes")
    public Recovery regenerate(@Valid @RequestBody Change input, HttpServletRequest request, HttpServletResponse response) {
        long id = reserve(request, response); var codes = mfa.regenerate(id, input.password(), input.code()); syncVersion(request); return codes;
    }
    private long reserve(HttpServletRequest request, HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        long id = current.require().getId();
        long retry = throttle.reserve("security", request.getRemoteAddr(), Long.toString(id));
        if (retry > 0) {
            response.setHeader("Retry-After", Long.toString(retry));
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Demasiados intentos. Espera " + retry + " segundos antes de volver a intentarlo.");
        }
        return id;
    }
    private void syncVersion(HttpServletRequest request) { request.getSession().setAttribute(LoginFlowService.VERSION, current.require().getSecurityVersion()); }
}
