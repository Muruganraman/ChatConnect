package com.chatconnect.service;

import com.chatconnect.dto.message.MessagePageResponse;
import com.chatconnect.dto.message.MessageResponse;
import com.chatconnect.dto.ws.MessageDeletedPayload;
import com.chatconnect.dto.ws.ReceiptUpdatePayload;
import com.chatconnect.dto.ws.WsEventType;
import com.chatconnect.dto.ws.WsOutboundEvent;
import com.chatconnect.entity.Conversation;
import com.chatconnect.entity.Message;
import com.chatconnect.entity.MessageDeletion;
import com.chatconnect.entity.MessageStatus;
import com.chatconnect.entity.MessageType;
import com.chatconnect.entity.User;
import com.chatconnect.exception.BadRequestException;
import com.chatconnect.exception.ForbiddenException;
import com.chatconnect.exception.ResourceNotFoundException;
import com.chatconnect.repository.BlockedUserRepository;
import com.chatconnect.repository.MessageDeletionRepository;
import com.chatconnect.repository.MessageRepository;
import com.chatconnect.repository.UserRepository;
import com.chatconnect.websocket.WebSocketEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class MessageService {

    private static final int MAX_MESSAGE_LENGTH = 4000;
    private static final int MAX_PAGE_SIZE = 100;

    private final MessageRepository messageRepository;
    private final MessageDeletionRepository messageDeletionRepository;
    private final UserRepository userRepository;
    private final BlockedUserRepository blockedUserRepository;
    private final ConversationService conversationService;
    private final WebSocketEventPublisher eventPublisher;

    public MessageService(MessageRepository messageRepository,
                          MessageDeletionRepository messageDeletionRepository,
                          UserRepository userRepository,
                          BlockedUserRepository blockedUserRepository,
                          ConversationService conversationService,
                          WebSocketEventPublisher eventPublisher) {
        this.messageRepository = messageRepository;
        this.messageDeletionRepository = messageDeletionRepository;
        this.userRepository = userRepository;
        this.blockedUserRepository = blockedUserRepository;
        this.conversationService = conversationService;
        this.eventPublisher = eventPublisher;
    }

    @Transactional(readOnly = true)
    public MessagePageResponse getConversationMessages(Long conversationId, Long currentUserId, int page, int size) {
        conversationService.assertParticipantAndGetConversation(conversationId, currentUserId);
        int safePage = Math.max(0, page);
        int safeSize = Math.min(Math.max(1, size), MAX_PAGE_SIZE);

        Page<Message> result = messageRepository.findByConversationIdOrderByNewestForUser(
                conversationId,
                currentUserId,
                PageRequest.of(safePage, safeSize)
        );
        List<MessageResponse> items = result.getContent().stream()
                .map(MessageResponse::from)
                .toList();

        return new MessagePageResponse(
                items,
                result.getNumber(),
                result.getSize(),
                result.getTotalElements(),
                result.getTotalPages(),
                result.hasNext()
        );
    }

    @Transactional
    public MessageResponse sendMessage(Long conversationId, Long senderId, String rawContent, String clientMessageId) {
        return sendMessage(conversationId, senderId, rawContent, clientMessageId, MessageType.TEXT, null, null);
    }

    /**
     * Persists a text, photo, or video message after enforcing participant membership and block checks,
     * then dispatches strictly to the two participants' active WebSocket sessions.
     */
    @Transactional
    public MessageResponse sendMessage(Long conversationId, Long senderId, String rawContent,
                                       String clientMessageId, MessageType rawType,
                                       String rawMediaUrl, String rawMediaPublicId) {
        MessageType type = rawType == null ? MessageType.TEXT : rawType;
        String mediaUrl = rawMediaUrl == null ? null : rawMediaUrl.trim();
        String mediaPublicId = rawMediaPublicId == null ? null : rawMediaPublicId.trim();
        String content;
        if (type == MessageType.TEXT) {
            content = validateAndNormalizeContent(rawContent);
            mediaUrl = null;
            mediaPublicId = null;
        } else {
            if (mediaUrl == null || !mediaUrl.startsWith("https://")) {
                throw new BadRequestException("INVALID_MEDIA_URL", "A valid HTTPS media URL is required.");
            }
            String trimmedCaption = rawContent == null ? "" : rawContent.trim();
            if (trimmedCaption.length() > MAX_MESSAGE_LENGTH) {
                throw new BadRequestException("MESSAGE_TOO_LONG", "Caption exceeds 4000 characters.");
            }
            content = trimmedCaption.isEmpty()
                    ? (type == MessageType.IMAGE ? "Photo" : "Video")
                    : trimmedCaption;
        }

        // Single JOIN FETCH retrieves conversation + both participants (cuts cross-region DB round-trips).
        var participants = conversationService.assertParticipantsAndGetAll(conversationId, senderId);
        Conversation conversation = participants.get(0).getConversation();
        User sender = participants.stream()
                .map(com.chatconnect.entity.ConversationParticipant::getUser)
                .filter(u -> u.getId().equals(senderId))
                .findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("Sender not found."));
        Long peerId = participants.stream()
                .map(com.chatconnect.entity.ConversationParticipant::getUser)
                .map(User::getId)
                .filter(id -> !id.equals(senderId))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("Private conversation is missing its second participant."));

        if (blockedUserRepository.isBlockedEitherWay(senderId, peerId)) {
            throw new ForbiddenException("USER_BLOCKED", "Messages cannot be sent because a block is active.");
        }

        Message message = new Message(conversation, sender, content, type, mediaUrl, mediaPublicId);
        message = messageRepository.save(message);

        MessageResponse initialResponse = MessageResponse.from(message);
        boolean deliveredNow = eventPublisher.sendToUser(
                peerId,
                WsOutboundEvent.of(WsEventType.NEW_MESSAGE, initialResponse)
        );

        MessageResponse finalResponse = initialResponse;
        if (deliveredNow) {
            message.setStatus(MessageStatus.DELIVERED);
            message = messageRepository.save(message);
            finalResponse = MessageResponse.from(message);
        }

        // Acknowledge sender (supports optimistic UI reconciliation across devices)
        eventPublisher.sendToUser(senderId, WsOutboundEvent.ack(finalResponse, clientMessageId));
        return finalResponse;
    }

    @Transactional
    public void markDelivered(Long conversationId, Long recipientId, Long messageId) {
        Long peerId = conversationService.assertParticipantAndGetPeerId(conversationId, recipientId);
        if (messageId != null) {
            Message msg = messageRepository.findByIdWithSenderAndConversation(messageId).orElse(null);
            if (msg == null
                    || !msg.getConversation().getId().equals(conversationId)
                    || msg.getSender().getId().equals(recipientId)) {
                return;
            }
            if (msg.getStatus() == MessageStatus.SENT) {
                msg.setStatus(MessageStatus.DELIVERED);
                messageRepository.save(msg);
                eventPublisher.sendToUser(
                        peerId,
                        WsOutboundEvent.of(
                                WsEventType.RECEIPT_UPDATE,
                                new ReceiptUpdatePayload(conversationId, List.of(messageId), MessageStatus.DELIVERED)
                        )
                );
            }
            return;
        }
        markAllPendingDeliveredForConversation(conversationId, recipientId, peerId);
    }

    @Transactional
    public void markPendingDeliveredForUser(Long recipientId) {
        List<Long> conversationIds = conversationService.getAllConversationIdsForUser(recipientId);
        for (Long conversationId : conversationIds) {
            Long peerId = conversationService.assertParticipantAndGetPeerId(conversationId, recipientId);
            markAllPendingDeliveredForConversation(conversationId, recipientId, peerId);
        }
    }

    @Transactional
    public void markConversationRead(Long conversationId, Long readerId) {
        Long peerId = conversationService.assertParticipantAndGetPeerId(conversationId, readerId);
        List<Long> ids = messageRepository.findIdsToMarkStatus(conversationId, readerId, MessageStatus.READ);
        if (ids.isEmpty()) {
            return;
        }
        messageRepository.updateStatusByIds(ids, MessageStatus.READ);
        eventPublisher.sendToUser(
                peerId,
                WsOutboundEvent.of(
                        WsEventType.RECEIPT_UPDATE,
                        new ReceiptUpdatePayload(conversationId, ids, MessageStatus.READ)
                )
        );
    }

    @Transactional
    public void deleteOwnMessage(Long messageId, Long currentUserId) {
        deleteMessage(messageId, currentUserId, "everyone");
    }

    /**
     * Deletes a message either only for the caller ("me") or for both participants ("everyone").
     * Only the message sender is permitted to delete for everyone.
     */
    @Transactional
    public void deleteMessage(Long messageId, Long currentUserId, String scope) {
        Message message = messageRepository.findByIdWithSenderAndConversation(messageId)
                .orElseThrow(() -> new ResourceNotFoundException("Message not found."));

        Long conversationId = message.getConversation().getId();
        Long peerId = conversationService.assertParticipantAndGetPeerId(conversationId, currentUserId);

        String normalizedScope = scope == null ? "everyone" : scope.trim().toLowerCase();
        if ("me".equals(normalizedScope)) {
            if (!messageDeletionRepository.existsByMessageIdAndUserId(messageId, currentUserId)) {
                User user = userRepository.getReferenceById(currentUserId);
                messageDeletionRepository.save(new MessageDeletion(message, user));
            }
            return;
        }

        if (!message.getSender().getId().equals(currentUserId)) {
            throw new ForbiddenException("NOT_MESSAGE_OWNER", "You can only delete your own messages for everyone.");
        }

        messageDeletionRepository.deleteAllByMessageId(messageId);
        messageRepository.delete(message);

        WsOutboundEvent deletedEvent = WsOutboundEvent.of(
                WsEventType.MESSAGE_DELETED,
                new MessageDeletedPayload(conversationId, messageId)
        );
        eventPublisher.sendToUsers(List.of(currentUserId, peerId), deletedEvent);
    }

    private void markAllPendingDeliveredForConversation(Long conversationId, Long recipientId, Long peerId) {
        List<Long> pendingIds = messageRepository.findUndeliveredMessageIds(conversationId, recipientId);
        if (pendingIds.isEmpty()) {
            return;
        }
        messageRepository.updateStatusByIds(pendingIds, MessageStatus.DELIVERED);
        eventPublisher.sendToUser(
                peerId,
                WsOutboundEvent.of(
                        WsEventType.RECEIPT_UPDATE,
                        new ReceiptUpdatePayload(conversationId, pendingIds, MessageStatus.DELIVERED)
                )
        );
    }

    private String validateAndNormalizeContent(String rawContent) {
        if (rawContent == null) {
            throw new BadRequestException("EMPTY_MESSAGE", "Message content cannot be blank.");
        }
        String trimmed = rawContent.trim();
        if (trimmed.isEmpty()) {
            throw new BadRequestException("EMPTY_MESSAGE", "Message content cannot be blank.");
        }
        if (trimmed.length() > MAX_MESSAGE_LENGTH) {
            throw new BadRequestException("MESSAGE_TOO_LONG", "Message exceeds the maximum length of 4000 characters.");
        }
        return trimmed;
    }
}
