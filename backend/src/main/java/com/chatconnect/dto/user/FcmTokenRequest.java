package com.chatconnect.dto.user;

import jakarta.validation.constraints.Size;

public record FcmTokenRequest(
        @Size(max = 512, message = "FCM token is too long.")
        String fcmToken
) {
}
