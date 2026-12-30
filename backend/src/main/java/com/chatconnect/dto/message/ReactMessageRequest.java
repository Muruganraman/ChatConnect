package com.chatconnect.dto.message;

import jakarta.validation.constraints.Size;

public record ReactMessageRequest(
        @Size(max = 16, message = "Emoji reaction is too long.")
        String emoji // blank/null removes user's reaction
) {
}
