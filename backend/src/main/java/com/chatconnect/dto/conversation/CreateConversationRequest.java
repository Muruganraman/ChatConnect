package com.chatconnect.dto.conversation;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record CreateConversationRequest(
        @NotNull(message = "participantId is required.")
        @Positive(message = "participantId must be a positive number.")
        Long participantId
) {
}
