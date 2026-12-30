package com.chatconnect.dto.message;

import com.chatconnect.entity.MessageType;
import jakarta.validation.constraints.Size;

public record SendMessageRequest(
        @Size(max = 4000, message = "Message content must not exceed 4000 characters.")
        String content,
        @Size(max = 64, message = "clientMessageId must not exceed 64 characters.")
        String clientMessageId,
        MessageType messageType,
        @Size(max = 1024, message = "mediaUrl must not exceed 1024 characters.")
        String mediaUrl,
        @Size(max = 255, message = "mediaPublicId must not exceed 255 characters.")
        String mediaPublicId,
        Long replyToMessageId,
        @Size(max = 200, message = "replyPreview must not exceed 200 characters.")
        String replyPreview,
        Boolean viewOnce
) {
    public SendMessageRequest(String content, String clientMessageId) {
        this(content, clientMessageId, MessageType.TEXT, null, null, null, null, false);
    }
}
