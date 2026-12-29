package com.chatconnect.dto.ws;

public enum WsInboundType {
    SEND_MESSAGE,
    MARK_DELIVERED,
    MARK_READ,
    TYPING,
    CALL_OFFER,
    CALL_ANSWER,
    CALL_ICE,
    CALL_RINGING,
    CALL_REJECT,
    CALL_END,
    PING
}
