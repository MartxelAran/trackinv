package com.trackinv.controller;

import com.trackinv.dto.SetupRequest;
import com.trackinv.dto.UserResponse;
import com.trackinv.service.AccountSetupService;
import com.trackinv.service.CurrentUserService;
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
    public AuthController(AccountSetupService setup, CurrentUserService users) { this.setup = setup; this.users = users; }

    @GetMapping("/status")
    public Map<String, Boolean> status() { return Map.of("initialized", setup.initialized(), "setupConfigured", setup.configured()); }

    @GetMapping("/csrf")
    public Map<String, String> csrf(CsrfToken token) { return Map.of("token", token.getToken(), "headerName", token.getHeaderName()); }

    @GetMapping("/me")
    public UserResponse me() { return UserResponse.from(users.require()); }

    @PostMapping("/setup") @ResponseStatus(HttpStatus.CREATED)
    public UserResponse setup(@Valid @RequestBody SetupRequest request) { return setup.setup(request); }
}
