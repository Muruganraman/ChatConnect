package com.chatconnect.dto.ws;

public record TypingPayload(
        Long conversationId,
        Long userId,
        boolean typing
) {
}
