package com.chatconnect.dto.status;

import com.chatconnect.entity.MessageType;

import java.time.Instant;

public record StatusResponse(
        Long id,
        Long userId,
        String username,
        MessageType statusType,
        String caption,
        String mediaUrl,
        String backgroundColor,
        boolean viewedByMe,
        long viewCount,
        Instant createdAt,
        Instant expiresAt
) {
}
