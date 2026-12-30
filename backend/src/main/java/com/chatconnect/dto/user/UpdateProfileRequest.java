package com.chatconnect.dto.user;

import jakarta.validation.constraints.Size;

public record UpdateProfileRequest(
        @Size(max = 1024, message = "Avatar URL is too long.")
        String avatarUrl,
        @Size(max = 200, message = "Bio must be 200 characters or fewer.")
        String bio
) {
}
