package com.chatconnect.dto.auth;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ResetPasswordRequest(
        @NotBlank(message = "Email or mobile number is required.")
        String identifier,
        @NotBlank(message = "OTP is required.")
        String otp,
        @NotBlank(message = "New password is required.")
        @Size(min = 8, max = 100, message = "Password must be at least 8 characters.")
        String newPassword
) {
}
