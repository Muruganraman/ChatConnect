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
        Instant createdAt,
        int disappearingSeconds
) {
    public ConversationResponse(Long id, UserResponse peer, MessageResponse lastMessage,
                                long unreadCount, boolean blockedByMe, boolean blockedByOther,
                                Instant createdAt) {
        this(id, peer, lastMessage, unreadCount, blockedByMe, blockedByOther, createdAt, 0);
    }
}
