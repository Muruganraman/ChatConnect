package com.chatconnect.service;

import com.chatconnect.dto.user.UserResponse;
import com.chatconnect.entity.OtpVerification;
import com.chatconnect.entity.User;
import com.chatconnect.exception.BadRequestException;
import com.chatconnect.exception.ConflictException;
import com.chatconnect.exception.ResourceNotFoundException;
import com.chatconnect.repository.BlockedUserRepository;
import com.chatconnect.repository.UserRepository;
import com.chatconnect.websocket.WebSocketSessionRegistry;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class UserService {

    private final UserRepository userRepository;
    private final BlockedUserRepository blockedUserRepository;
    private final PresenceService presenceService;
    private final OtpService otpService;
    private final WebSocketSessionRegistry sessionRegistry;

    public UserService(UserRepository userRepository,
                       BlockedUserRepository blockedUserRepository,
                       PresenceService presenceService,
                       OtpService otpService,
                       WebSocketSessionRegistry sessionRegistry) {
        this.userRepository = userRepository;
        this.blockedUserRepository = blockedUserRepository;
        this.presenceService = presenceService;
        this.otpService = otpService;
        this.sessionRegistry = sessionRegistry;
    }

    @Transactional(readOnly = true)
    public UserResponse getMe(Long currentUserId) {
        User user = getUserEntity(currentUserId);
        return new UserResponse(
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
    }

    @Transactional
    public UserResponse updateProfile(Long currentUserId, String avatarUrl, String bio) {
        User user = getUserEntity(currentUserId);
        if (avatarUrl != null) {
            String trimmed = avatarUrl.trim();
            if (!trimmed.isEmpty() && !trimmed.startsWith("https://")) {
                throw new BadRequestException("INVALID_AVATAR_URL", "Avatar URL must be HTTPS.");
            }
            user.setAvatarUrl(trimmed.isEmpty() ? null : trimmed);
        }
        if (bio != null) {
            String trimmedBio = bio.trim();
            user.setBio(trimmedBio.isEmpty() ? null : trimmedBio);
        }
        userRepository.save(user);
        return getMe(currentUserId);
    }

    @Transactional
    public void deleteAccount(Long currentUserId) {
        User user = getUserEntity(currentUserId);
        sessionRegistry.closeAllSessions(currentUserId);
        presenceService.handleUserOffline(currentUserId);
        userRepository.delete(user);
    }

    @Transactional
    public void updateFcmToken(Long currentUserId, String token) {
        User user = getUserEntity(currentUserId);
        user.setFcmToken(token == null || token.isBlank() ? null : token.trim());
        userRepository.save(user);
    }

    @Transactional(readOnly = true)
    public List<UserResponse> searchUsers(String query, Long currentUserId) {
        String trimmed = query == null ? "" : query.trim();
        if (trimmed.length() < 2) {
            throw new BadRequestException("INVALID_QUERY", "Search query must be at least 2 characters.");
        }
        if (trimmed.length() > 50) {
            throw new BadRequestException("INVALID_QUERY", "Search query must not exceed 50 characters.");
        }
        return userRepository.searchUsers(trimmed, currentUserId).stream()
                .map(user -> toPublicUserResponse(user, currentUserId))
                .toList();
    }

    @Transactional(readOnly = true)
    public UserResponse getUserById(Long targetUserId, Long currentUserId) {
        User user = getUserEntity(targetUserId);
        if (user.getId().equals(currentUserId)) {
            return getMe(currentUserId);
        }
        return toPublicUserResponse(user, currentUserId);
    }

    @Transactional
    public String requestMobileUpdateOtp(Long currentUserId, String rawNewMobile) {
        String mobile = rawNewMobile.trim();
        User user = getUserEntity(currentUserId);
        if (mobile.equals(user.getMobileNumber())) {
            throw new BadRequestException("SAME_MOBILE", "This is already your current mobile number.");
        }
        if (userRepository.existsByMobileNumber(mobile)) {
            throw new ConflictException("This mobile number is already linked to another account.");
        }
        otpService.issueAndSendOtp(
                currentUserId,
                OtpVerification.PURPOSE_MOBILE_UPDATE,
                null,
                mobile,
                true
        );
        return "OTP sent via SMS to " + mobile + ". Valid for 10 minutes.";
    }

    @Transactional
    public UserResponse verifyAndUpdateMobile(Long currentUserId, String rawNewMobile, String otp) {
        String mobile = rawNewMobile.trim();
        User user = getUserEntity(currentUserId);
        if (userRepository.existsByMobileNumber(mobile) && !mobile.equals(user.getMobileNumber())) {
            throw new ConflictException("This mobile number is already linked to another account.");
        }
        otpService.verifyOtpForUser(currentUserId, OtpVerification.PURPOSE_MOBILE_UPDATE, mobile, otp);
        user.setMobileNumber(mobile);
        userRepository.save(user);
        return getMe(currentUserId);
    }

    public User getUserEntity(Long userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found."));
    }

    public UserResponse toPublicUserResponse(User target, Long viewerUserId) {
        boolean blockedByMe = blockedUserRepository.existsByBlockerIdAndBlockedUserId(viewerUserId, target.getId());
        boolean blockedByOther = blockedUserRepository.existsByBlockerIdAndBlockedUserId(target.getId(), viewerUserId);
        boolean hidePresence = blockedByMe || blockedByOther;

        // Privacy: omit email address for other users; hide online/lastSeen when blocked.
        return new UserResponse(
                target.getId(),
                target.getUsername(),
                null,
                target.getMobileNumber(),
                !hidePresence && presenceService.isOnline(target.getId()),
                hidePresence ? null : target.getLastSeen(),
                target.getCreatedAt(),
                blockedByMe,
                blockedByOther,
                target.getAvatarUrl(),
                target.getBio()
        );
    }
}
