package com.trackinv.dto;

import com.trackinv.model.AppUser;

public record UserResponse(Long id, String email, String displayName) {
    public static UserResponse from(AppUser user) {
        return new UserResponse(user.getId(), user.getEmail(), user.getDisplayName());
    }
}
