package com.chatconnect.dto.user;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.Instant;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record UserResponse(
        Long id,
        String username,
        String email,
        String mobileNumber,
        boolean online,
        Instant lastSeen,
        Instant createdAt,
        Boolean blockedByMe,
        Boolean blockedByOther
) {
}
