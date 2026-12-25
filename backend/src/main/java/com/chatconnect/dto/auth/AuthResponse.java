package com.chatconnect.dto.auth;

import com.chatconnect.dto.user.UserResponse;

import java.time.Instant;

public record AuthResponse(
        String accessToken,
        String tokenType,
        Instant expiresAt,
        UserResponse user
) {
}
