package com.chatconnect.dto.ws;

import com.chatconnect.entity.MessageStatus;

import java.util.List;

public record ReceiptUpdatePayload(
        Long conversationId,
        List<Long> messageIds,
        MessageStatus status
) {
}
