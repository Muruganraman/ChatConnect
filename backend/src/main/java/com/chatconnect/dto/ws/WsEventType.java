package com.chatconnect.dto.ws;

public enum WsEventType {
    CONNECTED,
    NEW_MESSAGE,
    MESSAGE_ACK,
    MESSAGE_DELETED,
    RECEIPT_UPDATE,
    TYPING,
    PRESENCE,
    BLOCK_UPDATE,
    STATUS_UPDATE,
    PONG,
    ERROR
}
