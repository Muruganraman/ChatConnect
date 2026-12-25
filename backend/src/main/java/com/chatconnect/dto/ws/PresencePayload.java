package com.chatconnect.dto.ws;

import java.time.Instant;

public record PresencePayload(
        Long userId,
        boolean online,
        Instant lastSeen
) {
}
