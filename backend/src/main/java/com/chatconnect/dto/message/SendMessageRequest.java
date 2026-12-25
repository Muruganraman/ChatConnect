package com.chatconnect.dto.message;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record SendMessageRequest(
        @NotBlank(message = "Message content cannot be blank.")
        @Size(max = 4000, message = "Message content must not exceed 4000 characters.")
        String content,
        @Size(max = 64, message = "clientMessageId must not exceed 64 characters.")
        String clientMessageId
) {
}
