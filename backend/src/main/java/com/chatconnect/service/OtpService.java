package com.chatconnect.service;

import com.chatconnect.entity.OtpVerification;
import com.chatconnect.exception.BadRequestException;
import com.chatconnect.repository.OtpVerificationRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;

/**
 * Generates and verifies BCrypt-hashed 6-digit OTP codes, dispatching real SMS via Twilio
 * or real Email via Resend when provider credentials are configured via environment variables.
 * Never returns raw OTP codes in API responses.
 */
@Service
public class OtpService {

    private static final Logger log = LoggerFactory.getLogger(OtpService.class);
    private static final Duration OTP_TTL = Duration.ofMinutes(10);
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final OtpVerificationRepository otpRepository;
    private final PasswordEncoder passwordEncoder;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient = HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_1_1)
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    @Value("${app.otp.twilio.account-sid:}")
    private String twilioSid;

    @Value("${app.otp.twilio.auth-token:}")
    private String twilioToken;

    @Value("${app.otp.twilio.from-number:}")
    private String twilioFrom;

    @Value("${app.otp.resend.api-key:}")
    private String resendApiKey;

    @Value("${app.otp.resend.from-email:Chellam <onboarding@resend.dev>}")
    private String resendFrom;

    public OtpService(OtpVerificationRepository otpRepository,
                      PasswordEncoder passwordEncoder,
                      ObjectMapper objectMapper) {
        this.otpRepository = otpRepository;
        this.passwordEncoder = passwordEncoder;
        this.objectMapper = objectMapper;
    }

    public boolean isSmsConfigured() {
        return !isBlank(twilioSid) && !isBlank(twilioToken) && !isBlank(twilioFrom);
    }

    public boolean isEmailConfigured() {
        return !isBlank(resendApiKey);
    }

    @Transactional
    public String issueAndSendOtp(Long userId, String purpose, String emailTarget, String mobileTarget, boolean preferSms) {
        String code = String.format("%06d", SECURE_RANDOM.nextInt(1_000_000));
        String storeTarget;
        String channel;

        if (preferSms) {
            if (!isSmsConfigured()) {
                throw new BadRequestException(
                        "SMS_PROVIDER_NOT_CONFIGURED",
                        "SMS OTP provider is not configured on the server yet. Add TWILIO_ACCOUNT_SID, TWILIO_AUTH_TOKEN, and TWILIO_FROM_NUMBER in Render Environment."
                );
            }
            if (isBlank(mobileTarget)) {
                throw new BadRequestException("INVALID_MOBILE", "A valid mobile number is required for SMS OTP.");
            }
            sendSmsTwilio(mobileTarget, "Your Chellam verification OTP is " + code + ". Valid for 10 minutes.");
            storeTarget = mobileTarget.trim();
            channel = "SMS";
        } else if (isSmsConfigured() && !isBlank(mobileTarget)) {
            sendSmsTwilio(mobileTarget, "Your Chellam password reset OTP is " + code + ". Valid for 10 minutes.");
            storeTarget = mobileTarget.trim();
            channel = "SMS";
        } else if (isEmailConfigured() && !isBlank(emailTarget)) {
            sendEmailResend(
                    emailTarget,
                    "Chellam Password Reset OTP",
                    "Your Chellam password reset OTP is: " + code + "\n\nThis code expires in 10 minutes. Ignore if you did not request it."
            );
            storeTarget = emailTarget.trim().toLowerCase();
            channel = "email";
        } else {
            throw new BadRequestException(
                    "OTP_PROVIDER_NOT_CONFIGURED",
                    "OTP delivery is not configured on the server yet. Add TWILIO_* (SMS) or RESEND_API_KEY (Email) in Render Environment."
            );
        }

        OtpVerification record = new OtpVerification(
                userId,
                purpose,
                storeTarget,
                passwordEncoder.encode(code),
                Instant.now().plus(OTP_TTL)
        );
        otpRepository.save(record);
        return channel;
    }

    @Transactional
    public void verifyOtpForUser(Long userId, String purpose, String target, String rawOtp) {
        String normalized = target.trim();
        OtpVerification record = otpRepository
                .findFirstByUserIdAndPurposeAndTargetAndUsedFalseOrderByCreatedAtDesc(userId, purpose, normalized)
                .orElseGet(() -> otpRepository
                        .findFirstByUserIdAndPurposeAndTargetAndUsedFalseOrderByCreatedAtDesc(userId, purpose, normalized.toLowerCase())
                        .orElseThrow(() -> new BadRequestException("OTP_NOT_FOUND", "No active OTP found. Please request a new OTP.")));
        validateRecord(record, rawOtp);
    }

    @Transactional
    public OtpVerification verifyPasswordResetOtp(Long userId, String emailTarget, String mobileTarget, String rawOtp) {
        OtpVerification record = null;
        if (!isBlank(mobileTarget)) {
            record = otpRepository.findFirstByUserIdAndPurposeAndTargetAndUsedFalseOrderByCreatedAtDesc(
                    userId, OtpVerification.PURPOSE_PASSWORD_RESET, mobileTarget.trim()
            ).orElse(null);
        }
        if (record == null && !isBlank(emailTarget)) {
            record = otpRepository.findFirstByUserIdAndPurposeAndTargetAndUsedFalseOrderByCreatedAtDesc(
                    userId, OtpVerification.PURPOSE_PASSWORD_RESET, emailTarget.trim().toLowerCase()
            ).orElse(null);
        }
        if (record == null) {
            throw new BadRequestException("OTP_NOT_FOUND", "No active reset OTP found. Please request a new OTP.");
        }
        validateRecord(record, rawOtp);
        return record;
    }

    private void validateRecord(OtpVerification record, String rawOtp) {
        if (record.isUsed() || Instant.now().isAfter(record.getExpiresAt())) {
            throw new BadRequestException("OTP_EXPIRED", "OTP has expired. Please request a new one.");
        }
        if (record.getAttempts() >= record.getMaxAttempts()) {
            throw new BadRequestException("OTP_LOCKED", "Too many wrong attempts. Please request a new OTP.");
        }
        if (isBlank(rawOtp) || !passwordEncoder.matches(rawOtp.trim(), record.getOtpHash())) {
            record.incrementAttempts();
            otpRepository.save(record);
            throw new BadRequestException("INVALID_OTP", "Incorrect OTP. Please try again.");
        }
        record.setUsed(true);
        otpRepository.save(record);
    }

    private void sendSmsTwilio(String toNumber, String bodyText) {
        try {
            String url = "https://api.twilio.com/2010-04-01/Accounts/" + twilioSid.trim() + "/Messages.json";
            String form = "To=" + enc(toNumber.trim())
                    + "&From=" + enc(twilioFrom.trim())
                    + "&Body=" + enc(bodyText);
            String basicAuth = Base64.getEncoder().encodeToString(
                    (twilioSid.trim() + ":" + twilioToken.trim()).getBytes(StandardCharsets.UTF_8)
            );
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .timeout(Duration.ofSeconds(15))
                    .header("Authorization", "Basic " + basicAuth)
                    .header("Content-Type", "application/x-www-form-urlencoded")
                    .POST(HttpRequest.BodyPublishers.ofString(form))
                    .build();
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                log.warn("Twilio SMS OTP failed with status={}", response.statusCode());
                throw new BadRequestException("SMS_SEND_FAILED", "Could not send SMS OTP. Check mobile format (+91...) and Twilio config.");
            }
        } catch (BadRequestException ex) {
            throw ex;
        } catch (Exception ex) {
            log.warn("Twilio SMS OTP error type={}", ex.getClass().getSimpleName());
            throw new BadRequestException("SMS_SEND_FAILED", "Could not send SMS OTP right now.");
        }
    }

    private void sendEmailResend(String toEmail, String subject, String textBody) {
        try {
            String json = objectMapper.writeValueAsString(Map.of(
                    "from", resendFrom.trim(),
                    "to", new String[]{toEmail.trim()},
                    "subject", subject,
                    "text", textBody
            ));
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create("https://api.resend.com/emails"))
                    .timeout(Duration.ofSeconds(15))
                    .header("Authorization", "Bearer " + resendApiKey.trim())
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(json))
                    .build();
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                log.warn("Resend Email OTP failed with status={}", response.statusCode());
                throw new BadRequestException("EMAIL_SEND_FAILED", "Could not send email OTP right now.");
            }
        } catch (BadRequestException ex) {
            throw ex;
        } catch (Exception ex) {
            log.warn("Resend Email OTP error type={}", ex.getClass().getSimpleName());
            throw new BadRequestException("EMAIL_SEND_FAILED", "Could not send email OTP right now.");
        }
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }

    private static String enc(String v) {
        return URLEncoder.encode(v, StandardCharsets.UTF_8);
    }
}
