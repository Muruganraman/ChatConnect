package com.chatconnect.service;

import com.chatconnect.dto.auth.AuthResponse;
import com.chatconnect.dto.auth.ChangePasswordRequest;
import com.chatconnect.dto.auth.ForgotPasswordRequest;
import com.chatconnect.dto.auth.LoginRequest;
import com.chatconnect.dto.auth.RegisterRequest;
import com.chatconnect.dto.auth.ResetPasswordRequest;
import com.chatconnect.dto.user.UserResponse;
import com.chatconnect.entity.OtpVerification;
import com.chatconnect.entity.User;
import com.chatconnect.exception.BadRequestException;
import com.chatconnect.exception.ConflictException;
import com.chatconnect.exception.UnauthorizedException;
import com.chatconnect.repository.UserRepository;
import com.chatconnect.security.JwtTokenProvider;
import com.chatconnect.websocket.WebSocketSessionRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Locale;

@Service
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenProvider jwtTokenProvider;
    private final PresenceService presenceService;
    private final WebSocketSessionRegistry sessionRegistry;
    private final OtpService otpService;

    public AuthService(UserRepository userRepository,
                       PasswordEncoder passwordEncoder,
                       JwtTokenProvider jwtTokenProvider,
                       PresenceService presenceService,
                       WebSocketSessionRegistry sessionRegistry,
                       OtpService otpService) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtTokenProvider = jwtTokenProvider;
        this.presenceService = presenceService;
        this.sessionRegistry = sessionRegistry;
        this.otpService = otpService;
    }

    @Transactional
    public AuthResponse register(RegisterRequest request) {
        String normalizedUsername = request.username().trim();
        String normalizedEmail = request.email().trim().toLowerCase(Locale.ROOT);
        String normalizedMobile = request.mobileNumber().trim();

        if (userRepository.existsByUsernameIgnoreCase(normalizedUsername)) {
            throw new ConflictException("Username is already taken.");
        }
        if (userRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            throw new ConflictException("An account with this email already exists.");
        }
        if (userRepository.existsByMobileNumber(normalizedMobile)) {
            throw new ConflictException("An account with this mobile number already exists.");
        }

        String hashedPassword = passwordEncoder.encode(request.password());
        User user = new User(normalizedUsername, normalizedEmail, normalizedMobile, hashedPassword);
        user.setLastSeen(Instant.now());
        User saved = userRepository.save(user);

        JwtTokenProvider.GeneratedToken token = jwtTokenProvider.generateToken(saved);
        log.info("Registered new user id={}", saved.getId());
        return toAuthResponse(saved, token);
    }

    @Transactional
    public AuthResponse login(LoginRequest request) {
        String normalizedEmail = request.email().trim().toLowerCase(Locale.ROOT);
        User user = userRepository.findByEmailIgnoreCase(normalizedEmail)
                .orElseThrow(() -> new UnauthorizedException("Invalid email or password."));

        if (!passwordEncoder.matches(request.password(), user.getPassword())) {
            throw new UnauthorizedException("Invalid email or password.");
        }

        user.setLastSeen(Instant.now());
        userRepository.save(user);

        JwtTokenProvider.GeneratedToken token = jwtTokenProvider.generateToken(user);
        log.info("Authenticated user id={}", user.getId());
        return toAuthResponse(user, token);
    }

    /**
     * Increments token_version so all previously issued JWTs are immediately invalidated,
     * closes any active WebSocket sessions, and marks the user offline.
     */
    @Transactional
    public void logout(Long currentUserId) {
        userRepository.findById(currentUserId).ifPresent(user -> {
            user.incrementTokenVersion();
            user.setFcmToken(null);
            user.setLastSeen(Instant.now());
            userRepository.save(user);
        });
        sessionRegistry.closeAllSessions(currentUserId);
        presenceService.handleUserOffline(currentUserId);
        log.info("Logged out user id={}", currentUserId);
    }

    @Transactional
    public String requestPasswordResetOtp(ForgotPasswordRequest request) {
        User user = resolveUserByIdentifier(request.identifier());
        if (user == null) {
            throw new BadRequestException("ACCOUNT_NOT_FOUND", "No account found with that email or mobile number.");
        }
        String channel = otpService.issueAndSendOtp(
                user.getId(),
                OtpVerification.PURPOSE_PASSWORD_RESET,
                user.getEmail(),
                user.getMobileNumber(),
                false
        );
        return "OTP sent to your registered " + channel + ". Valid for 10 minutes.";
    }

    @Transactional
    public void resetPasswordWithOtp(ResetPasswordRequest request) {
        User user = resolveUserByIdentifier(request.identifier());
        if (user == null) {
            throw new BadRequestException("ACCOUNT_NOT_FOUND", "No account found with that email or mobile number.");
        }
        otpService.verifyPasswordResetOtp(user.getId(), user.getEmail(), user.getMobileNumber(), request.otp());
        user.setPassword(passwordEncoder.encode(request.newPassword()));
        user.incrementTokenVersion();
        user.setLastSeen(Instant.now());
        userRepository.save(user);
        sessionRegistry.closeAllSessions(user.getId());
        log.info("Password reset via OTP for user id={}", user.getId());
    }

    @Transactional
    public void changePassword(Long currentUserId, ChangePasswordRequest request) {
        User user = userRepository.findById(currentUserId)
                .orElseThrow(() -> new UnauthorizedException("User not found."));
        if (!passwordEncoder.matches(request.currentPassword(), user.getPassword())) {
            throw new BadRequestException("INVALID_CURRENT_PASSWORD", "Current password is incorrect.");
        }
        user.setPassword(passwordEncoder.encode(request.newPassword()));
        user.incrementTokenVersion();
        userRepository.save(user);
        sessionRegistry.closeAllSessions(user.getId());
        log.info("Password changed for user id={}", user.getId());
    }

    private User resolveUserByIdentifier(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String trimmed = raw.trim();
        if (trimmed.contains("@")) {
            return userRepository.findByEmailIgnoreCase(trimmed.toLowerCase(Locale.ROOT)).orElse(null);
        }
        return userRepository.findByMobileNumber(trimmed).orElse(null);
    }

    private AuthResponse toAuthResponse(User user, JwtTokenProvider.GeneratedToken token) {
        UserResponse userResponse = new UserResponse(
                user.getId(),
                user.getUsername(),
                user.getEmail(),
                user.getMobileNumber(),
                presenceService.isOnline(user.getId()),
                user.getLastSeen(),
                user.getCreatedAt(),
                false,
                false,
                user.getAvatarUrl(),
                user.getBio()
        );
        return new AuthResponse(token.token(), "Bearer", token.expiresAt(), userResponse);
    }
}
