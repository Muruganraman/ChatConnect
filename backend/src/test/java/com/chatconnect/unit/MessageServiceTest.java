package com.chatconnect.unit;

import com.chatconnect.entity.Conversation;
import com.chatconnect.entity.Message;
import com.chatconnect.entity.User;
import com.chatconnect.exception.BadRequestException;
import com.chatconnect.exception.ForbiddenException;
import com.chatconnect.repository.BlockedUserRepository;
import com.chatconnect.repository.MessageDeletionRepository;
import com.chatconnect.repository.MessageRepository;
import com.chatconnect.repository.StarredMessageRepository;
import com.chatconnect.repository.UserRepository;
import com.chatconnect.service.ConversationService;
import com.chatconnect.service.FcmService;
import com.chatconnect.service.MessageService;
import com.chatconnect.websocket.WebSocketEventPublisher;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MessageServiceTest {

    @Mock private MessageRepository messageRepository;
    @Mock private MessageDeletionRepository messageDeletionRepository;
    @Mock private StarredMessageRepository starredMessageRepository;
    @Mock private UserRepository userRepository;
    @Mock private BlockedUserRepository blockedUserRepository;
    @Mock private ConversationService conversationService;
    @Mock private WebSocketEventPublisher eventPublisher;
    @Mock private FcmService fcmService;

    private MessageService messageService;

    @BeforeEach
    void setUp() {
        messageService = new MessageService(
                messageRepository, messageDeletionRepository, starredMessageRepository,
                userRepository, blockedUserRepository, conversationService, eventPublisher, fcmService, new ObjectMapper()
        );
    }

    @Test
    void rejectsBlankMessage() {
        assertThrows(BadRequestException.class, () -> messageService.sendMessage(1L, 1L, "   ", null));
    }

    @Test
    void rejectsSendingWhenBlocked() {
        Conversation conv = new Conversation("1:2");
        conv.setId(10L);
        User u1 = new User("alice", "alice@example.com", "+15551111111", "hash");
        u1.setId(1L);
        User u2 = new User("bob", "bob@example.com", "+15552222222", "hash");
        u2.setId(2L);
        when(conversationService.assertParticipantsAndGetAll(10L, 1L)).thenReturn(java.util.List.of(
                new com.chatconnect.entity.ConversationParticipant(conv, u1, (byte) 1),
                new com.chatconnect.entity.ConversationParticipant(conv, u2, (byte) 2)
        ));
        when(blockedUserRepository.isBlockedEitherWay(1L, 2L)).thenReturn(true);

        assertThrows(ForbiddenException.class, () -> messageService.sendMessage(10L, 1L, "Hello", null));
    }

    @Test
    void rejectsDeletingAnotherUsersMessage() {
        User sender = new User("alice", "alice@example.com", "+15551111111", "hash");
        sender.setId(1L);
        Conversation conv = new Conversation("1:2");
        conv.setId(10L);
        Message msg = new Message(conv, sender, "Secret");
        msg.setId(55L);

        when(messageRepository.findByIdWithSenderAndConversation(55L)).thenReturn(Optional.of(msg));
        when(conversationService.assertParticipantAndGetPeerId(10L, 2L)).thenReturn(1L);

        assertThrows(ForbiddenException.class, () -> messageService.deleteOwnMessage(55L, 2L));
    }

    @Test
    void allowsDeletingOwnMessage() {
        User sender = new User("alice", "alice@example.com", "+15551111111", "hash");
        sender.setId(1L);
        Conversation conv = new Conversation("1:2");
        conv.setId(10L);
        Message msg = new Message(conv, sender, "Hello");
        msg.setId(55L);

        when(messageRepository.findByIdWithSenderAndConversation(55L)).thenReturn(Optional.of(msg));
        when(conversationService.assertParticipantAndGetPeerId(10L, 1L)).thenReturn(2L);

        messageService.deleteOwnMessage(55L, 1L);
        verify(messageRepository).delete(msg);
    }
}
