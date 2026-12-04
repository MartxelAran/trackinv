package com.trackinv.dto;
import jakarta.validation.constraints.*;
import java.util.Locale;
public record RegistrationRequest(@NotBlank @Email @Size(max=254) String email,
                                  @NotBlank @Size(max=100) String displayName,
                                  @NotBlank @Size(min=15,max=72) String password) {
    public RegistrationRequest {
        if(email!=null) email=email.trim().toLowerCase(Locale.ROOT);
        if(displayName!=null) displayName=displayName.trim();
    }
}
