package com.chatconnect.dto.status;

import com.chatconnect.entity.MessageType;
import jakarta.validation.constraints.Size;

public record CreateStatusRequest(
        MessageType statusType,
        @Size(max = 500, message = "Caption must not exceed 500 characters.")
        String caption,
        @Size(max = 1024, message = "mediaUrl must not exceed 1024 characters.")
        String mediaUrl,
        @Size(max = 255, message = "mediaPublicId must not exceed 255 characters.")
        String mediaPublicId,
        @Size(max = 16, message = "backgroundColor is too long.")
        String backgroundColor
) {
}
