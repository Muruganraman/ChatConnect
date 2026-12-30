package com.chatconnect.dto.ws;

public enum WsEventType {
    CONNECTED,
    NEW_MESSAGE,
    MESSAGE_ACK,
    MESSAGE_UPDATED,
    MESSAGE_DELETED,
    RECEIPT_UPDATE,
    TYPING,
    PRESENCE,
    BLOCK_UPDATE,
    STATUS_UPDATE,
    CALL_OFFER,
    CALL_ANSWER,
    CALL_ICE,
    CALL_RINGING,
    CALL_REJECT,
    CALL_END,
    PONG,
    ERROR
}
