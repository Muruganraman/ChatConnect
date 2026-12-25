package com.chatconnect.dto.ws;

public record MessageDeletedPayload(
        Long conversationId,
        Long messageId
) {
}
