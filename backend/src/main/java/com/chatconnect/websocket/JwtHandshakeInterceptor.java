package com.chatconnect.websocket;

import com.chatconnect.security.CustomUserDetailsService;
import com.chatconnect.security.JwtTokenProvider;
import com.chatconnect.security.UserPrincipal;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.http.server.ServletServerHttpRequest;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.server.HandshakeInterceptor;

import java.util.Map;
import java.util.Optional;

@Component
public class JwtHandshakeInterceptor implements HandshakeInterceptor {

    private static final Logger log = LoggerFactory.getLogger(JwtHandshakeInterceptor.class);
    private static final String BEARER_PREFIX = "Bearer ";

    private final JwtTokenProvider jwtTokenProvider;
    private final CustomUserDetailsService userDetailsService;

    @Value("${app.websocket.allow-query-token:false}")
    private boolean allowQueryToken;

    public JwtHandshakeInterceptor(JwtTokenProvider jwtTokenProvider,
                                   CustomUserDetailsService userDetailsService) {
        this.jwtTokenProvider = jwtTokenProvider;
        this.userDetailsService = userDetailsService;
    }

    @Override
    public boolean beforeHandshake(ServerHttpRequest request,
                                   ServerHttpResponse response,
                                   WebSocketHandler wsHandler,
                                   Map<String, Object> attributes) {
        String token = extractToken(request);
        if (token == null) {
            log.debug("Rejected unauthenticated WebSocket handshake.");
            response.setStatusCode(HttpStatus.UNAUTHORIZED);
            return false;
        }

        Optional<JwtTokenProvider.ParsedToken> parsed = jwtTokenProvider.parseAndValidate(token);
        if (parsed.isEmpty()) {
            log.debug("Rejected WebSocket handshake with invalid JWT.");
            response.setStatusCode(HttpStatus.UNAUTHORIZED);
            return false;
        }

        JwtTokenProvider.ParsedToken payload = parsed.get();
        try {
            UserPrincipal principal = userDetailsService.loadUserById(payload.userId());
            if (principal.getTokenVersion() != payload.tokenVersion()) {
                log.debug("Rejected WebSocket handshake with revoked JWT.");
                response.setStatusCode(HttpStatus.UNAUTHORIZED);
                return false;
            }
            attributes.put(WebSocketSessionRegistry.ATTR_USER_ID, principal.getId());
            return true;
        } catch (UsernameNotFoundException ex) {
            response.setStatusCode(HttpStatus.UNAUTHORIZED);
            return false;
        }
    }

    @Override
    public void afterHandshake(ServerHttpRequest request,
                               ServerHttpResponse response,
                               WebSocketHandler wsHandler,
                               Exception exception) {
        // No-op
    }

    private String extractToken(ServerHttpRequest request) {
        String authHeader = request.getHeaders().getFirst(HttpHeaders.AUTHORIZATION);
        if (authHeader != null && authHeader.startsWith(BEARER_PREFIX)) {
            String token = authHeader.substring(BEARER_PREFIX.length()).trim();
            if (!token.isEmpty()) {
                return token;
            }
        }
        if (allowQueryToken && request instanceof ServletServerHttpRequest servletRequest) {
            String queryToken = servletRequest.getServletRequest().getParameter("token");
            if (queryToken != null && !queryToken.isBlank()) {
                return queryToken.trim();
            }
        }
        return null;
    }
}
