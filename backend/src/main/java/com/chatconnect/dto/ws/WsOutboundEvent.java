package com.chatconnect.dto.ws;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.Instant;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record WsOutboundEvent(
        WsEventType type,
        Object payload,
        String clientMessageId,
        String errorCode,
        String errorMessage,
        Instant timestamp
) {
    public static WsOutboundEvent of(WsEventType type, Object payload) {
        return new WsOutboundEvent(type, payload, null, null, null, Instant.now());
    }

    public static WsOutboundEvent ack(Object payload, String clientMessageId) {
        return new WsOutboundEvent(WsEventType.MESSAGE_ACK, payload, clientMessageId, null, null, Instant.now());
    }

    public static WsOutboundEvent error(String code, String message, String clientMessageId) {
        return new WsOutboundEvent(WsEventType.ERROR, null, clientMessageId, code, message, Instant.now());
    }
}
