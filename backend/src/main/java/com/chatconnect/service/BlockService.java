package com.chatconnect.service;

import com.chatconnect.dto.user.UserResponse;
import com.chatconnect.dto.ws.BlockUpdatePayload;
import com.chatconnect.dto.ws.WsEventType;
import com.chatconnect.dto.ws.WsOutboundEvent;
import com.chatconnect.entity.BlockedUser;
import com.chatconnect.entity.Conversation;
import com.chatconnect.entity.User;
import com.chatconnect.exception.BadRequestException;
import com.chatconnect.exception.ResourceNotFoundException;
import com.chatconnect.repository.BlockedUserRepository;
import com.chatconnect.repository.ConversationRepository;
import com.chatconnect.repository.UserRepository;
import com.chatconnect.websocket.WebSocketEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class BlockService {

    private final BlockedUserRepository blockedUserRepository;
    private final UserRepository userRepository;
    private final ConversationRepository conversationRepository;
    private final WebSocketEventPublisher eventPublisher;

    public BlockService(BlockedUserRepository blockedUserRepository,
                        UserRepository userRepository,
                        ConversationRepository conversationRepository,
                        WebSocketEventPublisher eventPublisher) {
        this.blockedUserRepository = blockedUserRepository;
        this.userRepository = userRepository;
        this.conversationRepository = conversationRepository;
        this.eventPublisher = eventPublisher;
    }

    @Transactional
    public void blockUser(Long currentUserId, Long targetUserId) {
        if (currentUserId.equals(targetUserId)) {
            throw new BadRequestException("CANNOT_BLOCK_SELF", "You cannot block yourself.");
        }
        User blocker = userRepository.findById(currentUserId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found."));
        User target = userRepository.findById(targetUserId)
                .orElseThrow(() -> new ResourceNotFoundException("User to block was not found."));

        if (!blockedUserRepository.existsByBlockerIdAndBlockedUserId(currentUserId, targetUserId)) {
            blockedUserRepository.save(new BlockedUser(blocker, target));
        }

        notifyBlockUpdate(currentUserId, targetUserId, true);
    }

    @Transactional
    public void unblockUser(Long currentUserId, Long targetUserId) {
        if (currentUserId.equals(targetUserId)) {
            throw new BadRequestException("INVALID_REQUEST", "Invalid user identifier.");
        }
        blockedUserRepository.deleteByBlockerIdAndBlockedUserId(currentUserId, targetUserId);
        notifyBlockUpdate(currentUserId, targetUserId, false);
    }

    @Transactional(readOnly = true)
    public List<UserResponse> getBlockedUsers(Long currentUserId) {
        return blockedUserRepository.findAllByBlockerIdWithUser(currentUserId).stream()
                .map(entry -> {
                    User blocked = entry.getBlockedUser();
                    return new UserResponse(
                            blocked.getId(),
                            blocked.getUsername(),
                            null,
                            blocked.getMobileNumber(),
                            false,
                            null,
                            blocked.getCreatedAt(),
                            true,
                            false
                    );
                })
                .toList();
    }

    private void notifyBlockUpdate(Long blockerId, Long targetUserId, boolean blocked) {
        String pairKey = Conversation.buildPairKey(blockerId, targetUserId);
        Long conversationId = conversationRepository.findByPairKey(pairKey)
                .map(Conversation::getId)
                .orElse(null);

        WsOutboundEvent event = WsOutboundEvent.of(
                WsEventType.BLOCK_UPDATE,
                new BlockUpdatePayload(conversationId, blockerId, targetUserId, blocked)
        );
        eventPublisher.sendToUsers(List.of(blockerId, targetUserId), event);
    }
}
