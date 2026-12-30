package com.chatconnect.dto.user;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record MobileVerifyRequest(
        @NotBlank(message = "Mobile number is required.")
        @Pattern(regexp = "^\\+?[0-9]{10,15}$", message = "Enter a valid mobile number (e.g. +919876543210).")
        String newMobileNumber,
        @NotBlank(message = "OTP is required.")
        String otp
) {
}
