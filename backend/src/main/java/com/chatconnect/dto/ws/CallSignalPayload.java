package com.chatconnect.dto.ws;

import com.fasterxml.jackson.annotation.JsonInclude;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record CallSignalPayload(
        Long conversationId,
        Long fromUserId,
        String callerName,
        String callId,
        String callType,
        String sdp,
        String candidate,
        String sdpMid,
        Integer sdpMLineIndex
) {
}
