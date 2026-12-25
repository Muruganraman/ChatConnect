package com.chatconnect.websocket;

import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.WebSocketSession;

import java.io.IOException;
import java.util.Collections;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class WebSocketSessionRegistry {

    public static final String ATTR_USER_ID = "CHATCONNECT_USER_ID";

    private final ConcurrentHashMap<Long, Set<WebSocketSession>> sessionsByUser = new ConcurrentHashMap<>();

    /**
     * Registers a session for the given user.
     *
     * @return true if this is the user's first active session (transitioned offline -> online)
     */
    public boolean register(Long userId, WebSocketSession session) {
        boolean[] becameOnline = {false};
        sessionsByUser.compute(userId, (id, existing) -> {
            if (existing == null) {
                existing = ConcurrentHashMap.newKeySet();
                becameOnline[0] = true;
            } else if (existing.isEmpty()) {
                becameOnline[0] = true;
            }
            existing.add(session);
            return existing;
        });
        return becameOnline[0];
    }

    /**
     * Removes a session for the given user.
     *
     * @return true if this was the user's last active session (transitioned online -> offline)
     */
    public boolean unregister(Long userId, WebSocketSession session) {
        boolean[] becameOffline = {false};
        sessionsByUser.computeIfPresent(userId, (id, existing) -> {
            existing.remove(session);
            if (existing.isEmpty()) {
                becameOffline[0] = true;
                return null;
            }
            return existing;
        });
        return becameOffline[0];
    }

    public Set<WebSocketSession> getSessions(Long userId) {
        Set<WebSocketSession> sessions = sessionsByUser.get(userId);
        if (sessions == null || sessions.isEmpty()) {
            return Collections.emptySet();
        }
        return Set.copyOf(sessions);
    }

    public boolean isOnline(Long userId) {
        Set<WebSocketSession> sessions = sessionsByUser.get(userId);
        if (sessions == null) {
            return false;
        }
        return sessions.stream().anyMatch(WebSocketSession::isOpen);
    }

    /**
     * Closes all active sessions belonging to a user (e.g., on explicit logout).
     */
    public void closeAllSessions(Long userId) {
        Set<WebSocketSession> removed = sessionsByUser.remove(userId);
        if (removed == null) {
            return;
        }
        for (WebSocketSession session : removed) {
            try {
                if (session.isOpen()) {
                    session.close(CloseStatus.POLICY_VIOLATION.withReason("Logged out"));
                }
            } catch (IOException ignored) {
                // Best effort close
            }
        }
    }
}
