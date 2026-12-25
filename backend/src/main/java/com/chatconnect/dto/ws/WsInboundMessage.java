package com.chatconnect.dto.ws;

public record WsInboundMessage(
        WsInboundType type,
        Long conversationId,
        Long messageId,
        String content,
        String clientMessageId,
        Boolean typing
) {
}
