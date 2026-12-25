package com.chatconnect.dto.ws;

public record BlockUpdatePayload(
        Long conversationId,
        Long blockerId,
        Long blockedUserId,
        boolean blocked
) {
}
