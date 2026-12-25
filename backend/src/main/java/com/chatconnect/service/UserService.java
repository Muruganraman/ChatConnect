package com.chatconnect.service;

import com.chatconnect.dto.user.UserResponse;
import com.chatconnect.entity.User;
import com.chatconnect.exception.BadRequestException;
import com.chatconnect.exception.ResourceNotFoundException;
import com.chatconnect.repository.BlockedUserRepository;
import com.chatconnect.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class UserService {

    private final UserRepository userRepository;
    private final BlockedUserRepository blockedUserRepository;
    private final PresenceService presenceService;

    public UserService(UserRepository userRepository,
                       BlockedUserRepository blockedUserRepository,
                       PresenceService presenceService) {
        this.userRepository = userRepository;
        this.blockedUserRepository = blockedUserRepository;
        this.presenceService = presenceService;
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
                false
        );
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
                blockedByOther
        );
    }
}
