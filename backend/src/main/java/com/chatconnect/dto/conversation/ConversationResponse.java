package com.chatconnect.dto.conversation;

import com.chatconnect.dto.message.MessageResponse;
import com.chatconnect.dto.user.UserResponse;

import java.time.Instant;

public record ConversationResponse(
        Long id,
        UserResponse peer,
        MessageResponse lastMessage,
        long unreadCount,
        boolean blockedByMe,
        boolean blockedByOther,
        Instant createdAt
) {
}
