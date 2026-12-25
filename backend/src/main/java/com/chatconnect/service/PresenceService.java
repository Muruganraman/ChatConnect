package com.chatconnect.service;

import com.chatconnect.dto.ws.PresencePayload;
import com.chatconnect.dto.ws.WsEventType;
import com.chatconnect.dto.ws.WsOutboundEvent;
import com.chatconnect.repository.BlockedUserRepository;
import com.chatconnect.repository.ConversationParticipantRepository;
import com.chatconnect.repository.UserRepository;
import com.chatconnect.websocket.WebSocketEventPublisher;
import com.chatconnect.websocket.WebSocketSessionRegistry;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

@Service
public class PresenceService {

    private final UserRepository userRepository;
    private final ConversationParticipantRepository participantRepository;
    private final BlockedUserRepository blockedUserRepository;
    private final WebSocketSessionRegistry sessionRegistry;
    private final WebSocketEventPublisher eventPublisher;

    public PresenceService(UserRepository userRepository,
                           ConversationParticipantRepository participantRepository,
                           BlockedUserRepository blockedUserRepository,
                           WebSocketSessionRegistry sessionRegistry,
                           WebSocketEventPublisher eventPublisher) {
        this.userRepository = userRepository;
        this.participantRepository = participantRepository;
        this.blockedUserRepository = blockedUserRepository;
        this.sessionRegistry = sessionRegistry;
        this.eventPublisher = eventPublisher;
    }

    public boolean isOnline(Long userId) {
        return sessionRegistry.isOnline(userId);
    }

    @Transactional
    public void handleUserOnline(Long userId) {
        Instant now = Instant.now();
        userRepository.updateLastSeen(userId, now);
        notifyPeers(userId, true, now);
    }

    @Transactional
    public void handleUserOffline(Long userId) {
        Instant now = Instant.now();
        userRepository.updateLastSeen(userId, now);
        notifyPeers(userId, false, now);
    }

    private void notifyPeers(Long userId, boolean online, Instant lastSeen) {
        List<Long> peerIds = participantRepository.findAllPeerUserIds(userId);
        if (peerIds.isEmpty()) {
            return;
        }
        WsOutboundEvent event = WsOutboundEvent.of(
                WsEventType.PRESENCE,
                new PresencePayload(userId, online, lastSeen)
        );
        for (Long peerId : peerIds) {
            if (!blockedUserRepository.isBlockedEitherWay(userId, peerId)) {
                eventPublisher.sendToUser(peerId, event);
            }
        }
    }
}
