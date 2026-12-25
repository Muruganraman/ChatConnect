package com.chatconnect.unit;

import com.chatconnect.dto.conversation.ConversationResponse;
import com.chatconnect.entity.Conversation;
import com.chatconnect.entity.ConversationParticipant;
import com.chatconnect.entity.User;
import com.chatconnect.exception.BadRequestException;
import com.chatconnect.exception.ForbiddenException;
import com.chatconnect.repository.BlockedUserRepository;
import com.chatconnect.repository.ConversationParticipantRepository;
import com.chatconnect.repository.ConversationRepository;
import com.chatconnect.repository.MessageRepository;
import com.chatconnect.repository.UserRepository;
import com.chatconnect.service.ConversationService;
import com.chatconnect.service.PresenceService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ConversationServiceTest {

    @Mock private ConversationRepository conversationRepository;
    @Mock private ConversationParticipantRepository participantRepository;
    @Mock private UserRepository userRepository;
    @Mock private MessageRepository messageRepository;
    @Mock private BlockedUserRepository blockedUserRepository;
    @Mock private PresenceService presenceService;

    private ConversationService conversationService;

    @BeforeEach
    void setUp() {
        conversationService = new ConversationService(
                conversationRepository,
                participantRepository,
                userRepository,
                messageRepository,
                blockedUserRepository,
                presenceService
        );
    }

    @Test
    void rejectsSelfConversation() {
        assertThrows(BadRequestException.class, () -> conversationService.createOrGetConversation(1L, 1L));
    }

    @Test
    void returnsExistingConversationInsteadOfDuplicate() {
        User alice = buildUser(1L, "alice");
        User bob = buildUser(2L, "bob");
        Conversation conv = new Conversation("1:2");
        conv.setId(100L);
        conv.setCreatedAt(Instant.now());

        when(userRepository.findById(1L)).thenReturn(Optional.of(alice));
        when(userRepository.findById(2L)).thenReturn(Optional.of(bob));
        when(conversationRepository.findByPairKey("1:2")).thenReturn(Optional.of(conv));
        when(participantRepository.findByConversationIdWithUsers(100L)).thenReturn(List.of(
                new ConversationParticipant(conv, alice, (byte) 1),
                new ConversationParticipant(conv, bob, (byte) 2)
        ));
        when(messageRepository.findFirstByConversationIdOrderByCreatedAtDescIdDesc(100L)).thenReturn(Optional.empty());
        when(messageRepository.countUnreadMessages(100L, 1L)).thenReturn(0L);
        when(blockedUserRepository.existsByBlockerIdAndBlockedUserId(any(), any())).thenReturn(false);

        ConversationResponse response = conversationService.createOrGetConversation(1L, 2L);
        assertEquals(100L, response.id());
        assertEquals(2L, response.peer().id());
    }

    @Test
    void rejectsNonParticipantAccess() {
        Conversation conv = new Conversation("1:2");
        conv.setId(100L);
        when(conversationRepository.findById(100L)).thenReturn(Optional.of(conv));
        when(participantRepository.existsByConversationIdAndUserId(100L, 3L)).thenReturn(false);

        assertThrows(ForbiddenException.class, () -> conversationService.assertParticipantAndGetConversation(100L, 3L));
    }

    private User buildUser(Long id, String username) {
        User u = new User(username, username + "@example.com", "+1555000000" + id, "hash");
        u.setId(id);
        u.setCreatedAt(Instant.now());
        return u;
    }
}
