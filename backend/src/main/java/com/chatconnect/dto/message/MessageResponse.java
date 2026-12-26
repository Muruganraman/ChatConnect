package com.chatconnect.dto.message;

import com.chatconnect.entity.Message;
import com.chatconnect.entity.MessageStatus;
import com.chatconnect.entity.MessageType;

import java.time.Instant;

public record MessageResponse(
        Long id,
        Long conversationId,
        Long senderId,
        String senderUsername,
        String content,
        MessageType messageType,
        String mediaUrl,
        MessageStatus status,
        Instant createdAt
) {
    public static MessageResponse from(Message message) {
        return new MessageResponse(
                message.getId(),
                message.getConversation().getId(),
                message.getSender().getId(),
                message.getSender().getUsername(),
                message.getContent(),
                message.getMessageType() == null ? MessageType.TEXT : message.getMessageType(),
                message.getMediaUrl(),
                message.getStatus(),
                message.getCreatedAt()
        );
    }
}
