package com.trackinv.dto;
import jakarta.validation.constraints.*;
public record WatchlistRequest(@NotBlank @Size(max=255) String name, @NotBlank @Size(max=100) String symbol,
                              @NotNull @Pattern(regexp="[A-Z]{3}") String currency, @Size(max=1000) String notes) { }
