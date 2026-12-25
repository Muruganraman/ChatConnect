package com.chatconnect.service;

import com.chatconnect.dto.auth.AuthResponse;
import com.chatconnect.dto.auth.LoginRequest;
import com.chatconnect.dto.auth.RegisterRequest;
import com.chatconnect.dto.user.UserResponse;
import com.chatconnect.entity.User;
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

    public AuthService(UserRepository userRepository,
                       PasswordEncoder passwordEncoder,
                       JwtTokenProvider jwtTokenProvider,
                       PresenceService presenceService,
                       WebSocketSessionRegistry sessionRegistry) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtTokenProvider = jwtTokenProvider;
        this.presenceService = presenceService;
        this.sessionRegistry = sessionRegistry;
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
            user.setLastSeen(Instant.now());
            userRepository.save(user);
        });
        sessionRegistry.closeAllSessions(currentUserId);
        presenceService.handleUserOffline(currentUserId);
        log.info("Logged out user id={}", currentUserId);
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
                false
        );
        return new AuthResponse(token.token(), "Bearer", token.expiresAt(), userResponse);
    }
}
