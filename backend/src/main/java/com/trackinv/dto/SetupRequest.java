package com.trackinv.dto;

import jakarta.validation.constraints.*;

public record SetupRequest(@NotBlank @Size(max = 200) String setupToken,
        @NotBlank @Email @Size(max = 254) String email,
        @NotBlank @Size(max = 100) String displayName,
        @NotBlank @Size(min = 12, max = 72) String password,
        @AssertTrue(message = "Debes confirmar que los datos existentes son tuyos") boolean claimExistingData) { }
