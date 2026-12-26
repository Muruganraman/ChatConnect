package com.chatconnect.dto.media;

import com.chatconnect.entity.MessageType;

public record MediaUploadResponse(
        String url,
        String publicId,
        MessageType mediaType,
        long bytes
) {
}
