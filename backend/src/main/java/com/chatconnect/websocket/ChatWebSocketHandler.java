package com.chatconnect.websocket;

import com.chatconnect.dto.ws.CallSignalPayload;
import com.chatconnect.dto.ws.TypingPayload;
import com.chatconnect.dto.ws.WsEventType;
import com.chatconnect.dto.ws.WsInboundMessage;
import com.chatconnect.dto.ws.WsOutboundEvent;
import com.chatconnect.exception.ApiException;
import com.chatconnect.repository.BlockedUserRepository;
import com.chatconnect.repository.UserRepository;
import com.chatconnect.service.ConversationService;
import com.chatconnect.service.FcmService;
import com.chatconnect.service.MessageService;
import com.chatconnect.service.PresenceService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class ChatWebSocketHandler extends TextWebSocketHandler {

    private static final Logger log = LoggerFactory.getLogger(ChatWebSocketHandler.class);
    private static final long TYPING_THROTTLE_MS = 1_500L;

    private final WebSocketSessionRegistry sessionRegistry;
    private final WebSocketEventPublisher eventPublisher;
    private final PresenceService presenceService;
    private final MessageService messageService;
    private final ConversationService conversationService;
    private final BlockedUserRepository blockedUserRepository;
    private final UserRepository userRepository;
    private final FcmService fcmService;
    private final ObjectMapper objectMapper;
    // Immutable 1-to-1 peer cache (key: "conversationId:userId" -> peerId) avoids repeated DB hits on TYPING frames.
    private final ConcurrentHashMap<String, Long> peerCache = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Long> lastTypingSentMs = new ConcurrentHashMap<>();

    public ChatWebSocketHandler(WebSocketSessionRegistry sessionRegistry,
                                WebSocketEventPublisher eventPublisher,
                                PresenceService presenceService,
                                MessageService messageService,
                                ConversationService conversationService,
                                BlockedUserRepository blockedUserRepository,
                                UserRepository userRepository,
                                FcmService fcmService,
                                ObjectMapper objectMapper) {
        this.sessionRegistry = sessionRegistry;
        this.eventPublisher = eventPublisher;
        this.presenceService = presenceService;
        this.messageService = messageService;
        this.conversationService = conversationService;
        this.blockedUserRepository = blockedUserRepository;
        this.userRepository = userRepository;
        this.fcmService = fcmService;
        this.objectMapper = objectMapper;
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession session) throws Exception {
        Long userId = getAuthenticatedUserId(session);
        if (userId == null) {
            session.close(CloseStatus.POLICY_VIOLATION.withReason("Unauthenticated"));
            return;
        }

        boolean becameOnline = sessionRegistry.register(userId, session);
        eventPublisher.sendToSession(
                session,
                WsOutboundEvent.of(WsEventType.CONNECTED, Map.of("userId", userId))
        );

        // Flush any messages that arrived while the user was offline -> DELIVERED
        messageService.markPendingDeliveredForUser(userId);

        if (becameOnline) {
            presenceService.handleUserOnline(userId);
        }
        log.debug("WebSocket connected for user id={}", userId);
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) {
        Long userId = getAuthenticatedUserId(session);
        if (userId == null) {
            eventPublisher.sendToSession(
                    session,
                    WsOutboundEvent.error("UNAUTHORIZED", "Authentication required.", null)
            );
            return;
        }

        WsInboundMessage inbound;
        try {
            inbound = objectMapper.readValue(message.getPayload(), WsInboundMessage.class);
        } catch (Exception ex) {
            eventPublisher.sendToSession(
                    session,
                    WsOutboundEvent.error("INVALID_FRAME", "Malformed JSON message frame.", null)
            );
            return;
        }

        if (inbound.type() == null) {
            eventPublisher.sendToSession(
                    session,
                    WsOutboundEvent.error("INVALID_TYPE", "Message type is required.", inbound.clientMessageId())
            );
            return;
        }

        try {
            switch (inbound.type()) {
                case PING -> eventPublisher.sendToSession(
                        session,
                        WsOutboundEvent.of(WsEventType.PONG, Map.of("status", "ok"))
                );
                case SEND_MESSAGE -> handleSendMessage(userId, inbound);
                case MARK_DELIVERED -> handleMarkDelivered(userId, inbound);
                case MARK_READ -> handleMarkRead(userId, inbound);
                case TYPING -> handleTyping(userId, inbound);
                case CALL_OFFER -> handleCallSignal(userId, inbound, WsEventType.CALL_OFFER, true);
                case CALL_ANSWER -> handleCallSignal(userId, inbound, WsEventType.CALL_ANSWER, false);
                case CALL_ICE -> handleCallSignal(userId, inbound, WsEventType.CALL_ICE, false);
                case CALL_RINGING -> handleCallSignal(userId, inbound, WsEventType.CALL_RINGING, false);
                case CALL_REJECT -> handleCallSignal(userId, inbound, WsEventType.CALL_REJECT, false);
                case CALL_END -> handleCallSignal(userId, inbound, WsEventType.CALL_END, false);
            }
        } catch (ApiException ex) {
            eventPublisher.sendToSession(
                    session,
                    WsOutboundEvent.error(ex.getCode(), ex.getMessage(), inbound.clientMessageId())
            );
        } catch (Exception ex) {
            log.warn("WebSocket frame processing error type={}", ex.getClass().getSimpleName());
            eventPublisher.sendToSession(
                    session,
                    WsOutboundEvent.error("INTERNAL_ERROR", "Unable to process message.", inbound.clientMessageId())
            );
        }
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        Long userId = getAuthenticatedUserId(session);
        if (userId == null) {
            return;
        }
        boolean becameOffline = sessionRegistry.unregister(userId, session);
        if (becameOffline) {
            presenceService.handleUserOffline(userId);
        }
        log.debug("WebSocket disconnected for user id={}", userId);
    }

    @Override
    public void handleTransportError(WebSocketSession session, Throwable exception) {
        Long userId = getAuthenticatedUserId(session);
        if (userId != null) {
            boolean becameOffline = sessionRegistry.unregister(userId, session);
            if (becameOffline) {
                presenceService.handleUserOffline(userId);
            }
        }
    }

    private void handleSendMessage(Long userId, WsInboundMessage inbound) {
        if (inbound.conversationId() == null) {
            eventPublisher.sendToUser(
                    userId,
                    WsOutboundEvent.error("INVALID_CONVERSATION", "conversationId is required.", inbound.clientMessageId())
            );
            return;
        }
        // Authoritative participant + block validation occurs inside MessageService
        messageService.sendMessage(
                inbound.conversationId(),
                userId,
                inbound.content(),
                inbound.clientMessageId(),
                inbound.messageType(),
                inbound.mediaUrl(),
                inbound.mediaPublicId(),
                inbound.replyToMessageId(),
                inbound.replyPreview(),
                inbound.viewOnce()
        );
    }

    private void handleMarkDelivered(Long userId, WsInboundMessage inbound) {
        if (inbound.conversationId() == null) {
            return;
        }
        messageService.markDelivered(inbound.conversationId(), userId, inbound.messageId());
    }

    private void handleMarkRead(Long userId, WsInboundMessage inbound) {
        if (inbound.conversationId() == null) {
            return;
        }
        messageService.markConversationRead(inbound.conversationId(), userId);
    }

    private void handleTyping(Long userId, WsInboundMessage inbound) {
        if (inbound.conversationId() == null) {
            return;
        }
        String cacheKey = inbound.conversationId() + ":" + userId;
        boolean isTyping = Boolean.TRUE.equals(inbound.typing());
        long now = System.currentTimeMillis();
        if (isTyping) {
            Long last = lastTypingSentMs.get(cacheKey);
            if (last != null && (now - last) < TYPING_THROTTLE_MS) {
                return;
            }
            lastTypingSentMs.put(cacheKey, now);
        } else {
            lastTypingSentMs.remove(cacheKey);
        }

        // Verify membership once, then cache immutable 1-to-1 peerId so typing never stalls SEND_MESSAGE.
        Long peerId = peerCache.get(cacheKey);
        if (peerId == null) {
            peerId = conversationService.assertParticipantAndGetPeerId(inbound.conversationId(), userId);
            peerCache.put(cacheKey, peerId);
        }
        // Only check block status when starting to type (throttled to <= once per 1.5s, never per keystroke).
        if (isTyping && blockedUserRepository.isBlockedEitherWay(userId, peerId)) {
            return;
        }
        eventPublisher.sendToUser(
                peerId,
                WsOutboundEvent.of(
                        WsEventType.TYPING,
                        new TypingPayload(inbound.conversationId(), userId, isTyping)
                )
        );
    }

    /**
     * Relays WebRTC 1-to-1 audio/video call signaling strictly between the two verified participants.
     * No media passes through the backend — peer-to-peer WebRTC uses free STUN discovery.
     */
    private void handleCallSignal(Long userId, WsInboundMessage inbound, WsEventType eventType, boolean checkBlock) {
        if (inbound.conversationId() == null) {
            eventPublisher.sendToUser(
                    userId,
                    WsOutboundEvent.error("INVALID_CONVERSATION", "conversationId is required for calls.", null)
            );
            return;
        }
        String cacheKey = inbound.conversationId() + ":" + userId;
        Long peerId = peerCache.get(cacheKey);
        if (peerId == null) {
            peerId = conversationService.assertParticipantAndGetPeerId(inbound.conversationId(), userId);
            peerCache.put(cacheKey, peerId);
        }
        if (checkBlock && blockedUserRepository.isBlockedEitherWay(userId, peerId)) {
            eventPublisher.sendToUser(
                    userId,
                    WsOutboundEvent.error("USER_BLOCKED", "Cannot call a blocked user.", null)
            );
            return;
        }
        CallSignalPayload payload = new CallSignalPayload(
                inbound.conversationId(),
                userId,
                inbound.callerName(),
                inbound.callId(),
                inbound.callType(),
                inbound.sdp(),
                inbound.candidate(),
                inbound.sdpMid(),
                inbound.sdpMLineIndex()
        );
        boolean delivered = eventPublisher.sendToUser(peerId, WsOutboundEvent.of(eventType, payload));
        if (checkBlock) {
            userRepository.findById(peerId).ifPresent(peer -> {
                if (peer.getFcmToken() != null && !peer.getFcmToken().isBlank()) {
                    fcmService.sendIncomingCallNotificationAsync(
                            peer.getFcmToken(),
                            inbound.callerName(),
                            inbound.callType(),
                            inbound.conversationId(),
                            inbound.callId()
                    );
                }
            });
        }
        if (checkBlock && !delivered) {
            eventPublisher.sendToUser(
                    userId,
                    WsOutboundEvent.error("PEER_OFFLINE", "User is currently offline.", null)
            );
        }
    }

    private Long getAuthenticatedUserId(WebSocketSession session) {
        Object attr = session.getAttributes().get(WebSocketSessionRegistry.ATTR_USER_ID);
        return attr instanceof Long id ? id : null;
    }
}
