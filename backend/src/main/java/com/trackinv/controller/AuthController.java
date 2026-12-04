package com.trackinv.controller;

import com.trackinv.dto.SetupRequest;
import com.trackinv.dto.UserResponse;
import com.trackinv.service.AccountSetupService;
import com.trackinv.service.CurrentUserService;
import com.trackinv.service.RegistrationService;
import com.trackinv.service.AuthSessionPolicy;
import com.trackinv.dto.AuthStatusResponse;
import com.trackinv.dto.RegistrationRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.*;
import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final AccountSetupService setup;
    private final CurrentUserService users;
    private final RegistrationService registration;
    private final AuthSessionPolicy sessions;
    private final com.trackinv.service.EmailVerificationService email;
    public AuthController(AccountSetupService setup, CurrentUserService users,RegistrationService registration,AuthSessionPolicy sessions, com.trackinv.service.EmailVerificationService email) { this.setup = setup; this.users = users; this.registration=registration; this.sessions=sessions; this.email=email; }

    @GetMapping("/status")
    public AuthStatusResponse status() { boolean initialized=setup.initialized(); return new AuthStatusResponse(initialized,setup.configured(),registration.enabled()&&initialized&&email.available(),sessions.idleSeconds(),sessions.absoluteSeconds()); }

    @GetMapping("/csrf")
    public Map<String, String> csrf(CsrfToken token) { return Map.of("token", token.getToken(), "headerName", token.getHeaderName()); }

    @GetMapping("/me")
    public UserResponse me() { return UserResponse.from(users.require()); }

    @PostMapping("/setup") @ResponseStatus(HttpStatus.CREATED)
    public UserResponse setup(@Valid @RequestBody SetupRequest request) { return setup.setup(request); }

    @PostMapping("/register") @ResponseStatus(HttpStatus.CREATED)
    public UserResponse register(@Valid @RequestBody RegistrationRequest request) { return registration.register(request); }
}
