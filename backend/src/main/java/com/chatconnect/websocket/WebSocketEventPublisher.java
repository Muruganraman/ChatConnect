package com.chatconnect.websocket;

import com.chatconnect.dto.ws.WsOutboundEvent;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

import java.io.IOException;
import java.util.Collection;
import java.util.Set;

@Component
public class WebSocketEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(WebSocketEventPublisher.class);

    private final WebSocketSessionRegistry sessionRegistry;
    private final ObjectMapper objectMapper;

    public WebSocketEventPublisher(WebSocketSessionRegistry sessionRegistry, ObjectMapper objectMapper) {
        this.sessionRegistry = sessionRegistry;
        this.objectMapper = objectMapper;
    }

    /**
     * Sends an event strictly to the active WebSocket sessions belonging to a single user.
     *
     * @return true if the event was successfully dispatched to at least one open session
     */
    public boolean sendToUser(Long userId, WsOutboundEvent event) {
        Set<WebSocketSession> sessions = sessionRegistry.getSessions(userId);
        if (sessions.isEmpty()) {
            return false;
        }
        String payload = serialize(event);
        if (payload == null) {
            return false;
        }
        boolean delivered = false;
        for (WebSocketSession session : sessions) {
            if (sendRaw(session, payload)) {
                delivered = true;
            }
        }
        return delivered;
    }

    public void sendToUsers(Collection<Long> userIds, WsOutboundEvent event) {
        if (userIds == null || userIds.isEmpty()) {
            return;
        }
        String payload = serialize(event);
        if (payload == null) {
            return;
        }
        for (Long userId : userIds) {
            for (WebSocketSession session : sessionRegistry.getSessions(userId)) {
                sendRaw(session, payload);
            }
        }
    }

    public boolean sendToSession(WebSocketSession session, WsOutboundEvent event) {
        String payload = serialize(event);
        return payload != null && sendRaw(session, payload);
    }

    private String serialize(WsOutboundEvent event) {
        try {
            return objectMapper.writeValueAsString(event);
        } catch (IOException ex) {
            log.warn("Failed to serialize WebSocket event type={}", event.type());
            return null;
        }
    }

    private boolean sendRaw(WebSocketSession session, String jsonPayload) {
        if (!session.isOpen()) {
            return false;
        }
        synchronized (session) {
            try {
                session.sendMessage(new TextMessage(jsonPayload));
                return true;
            } catch (IOException | IllegalStateException ex) {
                log.debug("Failed to deliver WebSocket frame to session={}", session.getId());
                return false;
            }
        }
    }
}
