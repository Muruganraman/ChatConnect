package com.chatconnect.dto.ws;

import com.chatconnect.entity.MessageType;

public record WsInboundMessage(
        WsInboundType type,
        Long conversationId,
        Long messageId,
        String content,
        String clientMessageId,
        Boolean typing,
        MessageType messageType,
        String mediaUrl,
        String mediaPublicId,
        String callId,
        String callType,
        String sdp,
        String candidate,
        String sdpMid,
        Integer sdpMLineIndex,
        String callerName,
        Long replyToMessageId,
        String replyPreview,
        Boolean viewOnce
) {
    public WsInboundMessage(WsInboundType type, Long conversationId, Long messageId,
                            String content, String clientMessageId, Boolean typing) {
        this(type, conversationId, messageId, content, clientMessageId, typing,
                null, null, null, null, null, null, null, null, null, null, null, null, false);
    }
}
