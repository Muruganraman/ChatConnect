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
        Boolean blockedByOther,
        String avatarUrl,
        String bio
) {
    public UserResponse(Long id, String username, String email, String mobileNumber,
                        boolean online, Instant lastSeen, Instant createdAt,
                        Boolean blockedByMe, Boolean blockedByOther) {
        this(id, username, email, mobileNumber, online, lastSeen, createdAt, blockedByMe, blockedByOther, null, null);
    }
}
