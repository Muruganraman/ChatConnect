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
        Instant createdAt,
        Long replyToMessageId,
        String replyPreview,
        Instant editedAt,
        boolean pinned,
        String reactions,
        boolean starred,
        boolean viewOnce,
        boolean viewOnceOpened,
        Instant expiresAt
) {
    public static MessageResponse from(Message message) {
        return from(message, false);
    }

    public static MessageResponse from(Message message, boolean starred) {
        return new MessageResponse(
                message.getId(),
                message.getConversation().getId(),
                message.getSender().getId(),
                message.getSender().getUsername(),
                message.getContent(),
                message.getMessageType() == null ? MessageType.TEXT : message.getMessageType(),
                message.isViewOnceOpened() ? null : message.getMediaUrl(),
                message.getStatus(),
                message.getCreatedAt(),
                message.getReplyToMessageId(),
                message.getReplyPreview(),
                message.getEditedAt(),
                message.isPinned(),
                message.getReactions(),
                starred,
                message.isViewOnce(),
                message.isViewOnceOpened(),
                message.getExpiresAt()
        );
    }
}
