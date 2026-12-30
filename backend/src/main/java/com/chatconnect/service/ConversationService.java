package com.chatconnect.service;

import com.chatconnect.dto.conversation.ConversationResponse;
import com.chatconnect.dto.message.MessageResponse;
import com.chatconnect.dto.user.UserResponse;
import com.chatconnect.entity.Conversation;
import com.chatconnect.entity.ConversationParticipant;
import com.chatconnect.entity.User;
import com.chatconnect.exception.BadRequestException;
import com.chatconnect.exception.ForbiddenException;
import com.chatconnect.exception.ResourceNotFoundException;
import com.chatconnect.repository.BlockedUserRepository;
import com.chatconnect.repository.ConversationParticipantRepository;
import com.chatconnect.repository.ConversationRepository;
import com.chatconnect.repository.MessageRepository;
import com.chatconnect.repository.UserRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

@Service
public class ConversationService {

    private final ConversationRepository conversationRepository;
    private final ConversationParticipantRepository participantRepository;
    private final UserRepository userRepository;
    private final MessageRepository messageRepository;
    private final BlockedUserRepository blockedUserRepository;
    private final PresenceService presenceService;

    public ConversationService(ConversationRepository conversationRepository,
                               ConversationParticipantRepository participantRepository,
                               UserRepository userRepository,
                               MessageRepository messageRepository,
                               BlockedUserRepository blockedUserRepository,
                               PresenceService presenceService) {
        this.conversationRepository = conversationRepository;
        this.participantRepository = participantRepository;
        this.userRepository = userRepository;
        this.messageRepository = messageRepository;
        this.blockedUserRepository = blockedUserRepository;
        this.presenceService = presenceService;
    }

    /**
     * Gets an existing 1-to-1 conversation between currentUser and targetUser, or creates
     * a new one strictly containing exactly two participants. Duplicate conversations are
     * prevented both logically and via the unique canonical pair_key DB constraint.
     */
    @Transactional
    public ConversationResponse createOrGetConversation(Long currentUserId, Long targetUserId) {
        if (currentUserId.equals(targetUserId)) {
            throw new BadRequestException("CANNOT_CHAT_SELF", "You cannot start a conversation with yourself.");
        }

        User currentUser = userRepository.findById(currentUserId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found."));
        User targetUser = userRepository.findById(targetUserId)
                .orElseThrow(() -> new ResourceNotFoundException("Selected user was not found."));

        String pairKey = Conversation.buildPairKey(currentUserId, targetUserId);
        Optional<Conversation> existing = conversationRepository.findByPairKey(pairKey);
        if (existing.isPresent()) {
            return buildConversationResponse(existing.get(), currentUserId);
        }

        if (blockedUserRepository.isBlockedEitherWay(currentUserId, targetUserId)) {
            throw new ForbiddenException("USER_BLOCKED", "You cannot start a conversation with a blocked user.");
        }

        try {
            Conversation conversation = conversationRepository.saveAndFlush(new Conversation(pairKey));
            // Store strictly two participants in slots 1 and 2 in deterministic userId order.
            User first = currentUserId < targetUserId ? currentUser : targetUser;
            User second = currentUserId < targetUserId ? targetUser : currentUser;
            participantRepository.saveAndFlush(new ConversationParticipant(conversation, first, (byte) 1));
            participantRepository.saveAndFlush(new ConversationParticipant(conversation, second, (byte) 2));

            long count = participantRepository.countByConversationId(conversation.getId());
            if (count != 2L) {
                throw new IllegalStateException("Conversation invariant violated: expected exactly 2 participants.");
            }
            return buildConversationResponse(conversation, currentUserId);
        } catch (DataIntegrityViolationException ex) {
            // Handle concurrent creation race by returning the already-created conversation.
            Conversation concurrent = conversationRepository.findByPairKey(pairKey)
                    .orElseThrow(() -> ex);
            return buildConversationResponse(concurrent, currentUserId);
        }
    }

    @Transactional(readOnly = true)
    public List<ConversationResponse> listUserConversations(Long currentUserId) {
        List<ConversationParticipant> memberships = participantRepository.findByUserIdWithConversation(currentUserId);
        return memberships.stream()
                .map(membership -> buildConversationResponse(membership.getConversation(), currentUserId))
                .sorted(Comparator.comparing(
                        (ConversationResponse c) -> c.lastMessage() != null ? c.lastMessage().createdAt() : c.createdAt(),
                        Comparator.reverseOrder()
                ))
                .toList();
    }

    @Transactional(readOnly = true)
    public ConversationResponse getConversation(Long conversationId, Long currentUserId) {
        Conversation conversation = assertParticipantAndGetConversation(conversationId, currentUserId);
        return buildConversationResponse(conversation, currentUserId);
    }

    /**
     * Authoritative membership check enforced on EVERY REST request and WebSocket frame.
     */
    @Transactional(readOnly = true)
    public Conversation assertParticipantAndGetConversation(Long conversationId, Long userId) {
        if (conversationId == null || conversationId <= 0) {
            throw new BadRequestException("INVALID_CONVERSATION", "Invalid conversation ID.");
        }
        Conversation conversation = conversationRepository.findById(conversationId)
                .orElseThrow(() -> new ResourceNotFoundException("Conversation not found."));
        if (!participantRepository.existsByConversationIdAndUserId(conversationId, userId)) {
            throw new ForbiddenException("NOT_PARTICIPANT", "You are not authorized to access this conversation.");
        }
        return conversation;
    }

    @Transactional(readOnly = true)
    public List<ConversationParticipant> assertParticipantsAndGetAll(Long conversationId, Long userId) {
        if (conversationId == null || conversationId <= 0) {
            throw new BadRequestException("INVALID_CONVERSATION", "Invalid conversation ID.");
        }
        List<ConversationParticipant> participants =
                participantRepository.findByConversationIdWithUsers(conversationId);
        if (participants.isEmpty()) {
            throw new ResourceNotFoundException("Conversation not found.");
        }
        boolean isMember = participants.stream().anyMatch(cp -> cp.getUser().getId().equals(userId));
        if (!isMember) {
            throw new ForbiddenException("NOT_PARTICIPANT", "You are not authorized to access this conversation.");
        }
        if (participants.size() != 2) {
            throw new IllegalStateException("Conversation invariant violated: expected exactly 2 participants.");
        }
        return participants;
    }

    @Transactional(readOnly = true)
    public Long assertParticipantAndGetPeerId(Long conversationId, Long userId) {
        assertParticipantAndGetConversation(conversationId, userId);
        return participantRepository.findOtherParticipantId(conversationId, userId)
                .orElseThrow(() -> new IllegalStateException("Private conversation is missing its second participant."));
    }

    @Transactional(readOnly = true)
    public List<Long> getAllConversationIdsForUser(Long userId) {
        return participantRepository.findByUserIdWithConversation(userId).stream()
                .map(cp -> cp.getConversation().getId())
                .toList();
    }

    private ConversationResponse buildConversationResponse(Conversation conversation, Long currentUserId) {
        List<ConversationParticipant> participants =
                participantRepository.findByConversationIdWithUsers(conversation.getId());
        if (participants.size() != 2) {
            throw new IllegalStateException("Conversation invariant violated: expected exactly 2 participants.");
        }

        User peer = participants.stream()
                .map(ConversationParticipant::getUser)
                .filter(u -> !u.getId().equals(currentUserId))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("Peer participant not found."));

        boolean blockedByMe = blockedUserRepository.existsByBlockerIdAndBlockedUserId(currentUserId, peer.getId());
        boolean blockedByOther = blockedUserRepository.existsByBlockerIdAndBlockedUserId(peer.getId(), currentUserId);
        boolean hidePresence = blockedByMe || blockedByOther;

        UserResponse peerResponse = new UserResponse(
                peer.getId(),
                peer.getUsername(),
                null,
                peer.getMobileNumber(),
                !hidePresence && presenceService.isOnline(peer.getId()),
                hidePresence ? null : peer.getLastSeen(),
                peer.getCreatedAt(),
                blockedByMe,
                blockedByOther,
                peer.getAvatarUrl(),
                peer.getBio()
        );

        MessageResponse lastMessage = messageRepository
                .findLatestVisibleForUser(conversation.getId(), currentUserId, Instant.now(), PageRequest.of(0, 1))
                .stream()
                .findFirst()
                .map(MessageResponse::from)
                .orElse(null);

        long unreadCount = messageRepository.countUnreadMessages(conversation.getId(), currentUserId);

        return new ConversationResponse(
                conversation.getId(),
                peerResponse,
                lastMessage,
                unreadCount,
                blockedByMe,
                blockedByOther,
                conversation.getCreatedAt(),
                conversation.getDisappearingSeconds()
        );
    }

    @Transactional
    public ConversationResponse setDisappearingTimer(Long conversationId, Long currentUserId, int seconds) {
        if (seconds != 0 && seconds != 86400 && seconds != 604800) {
            throw new BadRequestException("INVALID_TIMER", "Allowed values: 0 (off), 86400 (24h), 604800 (7d).");
        }
        Conversation conversation = assertParticipantAndGetConversation(conversationId, currentUserId);
        conversation.setDisappearingSeconds(seconds);
        conversationRepository.save(conversation);
        return buildConversationResponse(conversation, currentUserId);
    }
}
