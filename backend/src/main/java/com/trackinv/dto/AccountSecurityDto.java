package com.trackinv.dto;

import jakarta.validation.constraints.*;
import java.util.List;

public final class AccountSecurityDto {
    private AccountSecurityDto() { }
    public record Status(boolean emailVerified, boolean mfaEnabled, boolean mfaAvailable, int recoveryCodesRemaining) { }
    public record Password(@NotBlank @Size(max = 72) String password) { }
    public record Code(@NotBlank @Size(max = 64) String code) { }
    public record Change(@NotBlank @Size(max = 72) String password, @NotBlank @Size(max = 64) String code) { }
    public record Enrollment(String secret, String issuer, String account) { }
    public record Recovery(List<String> codes) { }
    public record Token(@NotBlank @Pattern(regexp = "[A-Za-z0-9_-]{43}") String token) { }
    public record Email(@NotBlank @jakarta.validation.constraints.Email @Size(max = 254) String email) { }
}
