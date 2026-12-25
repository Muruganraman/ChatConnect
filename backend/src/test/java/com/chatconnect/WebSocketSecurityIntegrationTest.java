package com.chatconnect;

import com.chatconnect.dto.auth.RegisterRequest;
import com.chatconnect.dto.conversation.CreateConversationRequest;
import com.chatconnect.dto.ws.WsInboundMessage;
import com.chatconnect.dto.ws.WsInboundType;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import java.net.URI;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class WebSocketSecurityIntegrationTest {

    @LocalServerPort private int port;
    @Autowired private TestRestTemplate restTemplate;
    @Autowired private ObjectMapper objectMapper;

    private record TestUser(long id, String token) {
    }

    private TestUser register(String prefix) throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 6);
        String mobile = "+1" + String.format("%010d", Math.abs(suffix.hashCode()) % 1_000_000_000L);
        RegisterRequest req = new RegisterRequest(prefix + "_" + suffix, prefix + "_" + suffix + "@ws.test", mobile, "WsPass!1234");
        ResponseEntity<String> resp = restTemplate.postForEntity("/api/auth/register", req, String.class);
        JsonNode root = objectMapper.readTree(resp.getBody());
        return new TestUser(
                root.path("data").path("user").path("id").asLong(),
                root.path("data").path("accessToken").asText()
        );
    }

    private WebSocketSession connect(String token, BlockingQueue<JsonNode> inbox) throws Exception {
        StandardWebSocketClient client = new StandardWebSocketClient();
        WebSocketHttpHeaders headers = new WebSocketHttpHeaders();
        if (token != null) {
            headers.add(HttpHeaders.AUTHORIZATION, "Bearer " + token);
        }
        return client.execute(new TextWebSocketHandler() {
            @Override
            protected void handleTextMessage(WebSocketSession session, TextMessage message) throws Exception {
                inbox.offer(objectMapper.readTree(message.getPayload()));
            }
        }, headers, URI.create("ws://localhost:" + port + "/ws/chat")).get(5, TimeUnit.SECONDS);
    }

    private JsonNode waitForEvent(BlockingQueue<JsonNode> queue, String expectedType) throws InterruptedException {
        long deadline = System.currentTimeMillis() + 5000;
        while (System.currentTimeMillis() < deadline) {
            JsonNode event = queue.poll(500, TimeUnit.MILLISECONDS);
            if (event != null && expectedType.equals(event.path("type").asText())) {
                return event;
            }
        }
        return null;
    }

    @Test
    void rejectsUnauthenticatedHandshakeAndEnforcesPrivateDelivery() throws Exception {
        // 1. Unauthenticated connection must fail
        BlockingQueue<JsonNode> anonInbox = new LinkedBlockingQueue<>();
        assertThrows(ExecutionException.class, () -> connect(null, anonInbox));

        // 2. Register A, B, and C
        TestUser userA = register("wsa");
        TestUser userB = register("wsb");
        TestUser userC = register("wsc");

        // 3. Create A-B conversation
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.setBearerAuth(userA.token());
        ResponseEntity<String> convResp = restTemplate.postForEntity(
                "/api/conversations",
                new HttpEntity<>(new CreateConversationRequest(userB.id()), headers),
                String.class
        );
        long convId = objectMapper.readTree(convResp.getBody()).path("data").path("id").asLong();

        // 4. Connect A, B, and C
        BlockingQueue<JsonNode> inboxA = new LinkedBlockingQueue<>();
        BlockingQueue<JsonNode> inboxB = new LinkedBlockingQueue<>();
        BlockingQueue<JsonNode> inboxC = new LinkedBlockingQueue<>();

        WebSocketSession sessionA = connect(userA.token(), inboxA);
        WebSocketSession sessionB = connect(userB.token(), inboxB);
        WebSocketSession sessionC = connect(userC.token(), inboxC);

        try {
            assertNotNull(waitForEvent(inboxA, "CONNECTED"));
            assertNotNull(waitForEvent(inboxB, "CONNECTED"));
            assertNotNull(waitForEvent(inboxC, "CONNECTED"));

            // 5. A sends private message to B via WebSocket
            WsInboundMessage msg = new WsInboundMessage(
                    WsInboundType.SEND_MESSAGE, convId, null, "Real-time private hello", "tmp-1", null
            );
            sessionA.sendMessage(new TextMessage(objectMapper.writeValueAsString(msg)));

            JsonNode ackA = waitForEvent(inboxA, "MESSAGE_ACK");
            JsonNode receivedB = waitForEvent(inboxB, "NEW_MESSAGE");
            assertNotNull(ackA);
            assertNotNull(receivedB);
            assertEquals("Real-time private hello", receivedB.path("payload").path("content").asText());
            assertEquals("DELIVERED", ackA.path("payload").path("status").asText());

            // 6. C must NOT receive A-B's message
            assertNull(waitForEvent(inboxC, "NEW_MESSAGE"));

            // 7. C attempting to send into A-B conversation receives NOT_PARTICIPANT error
            WsInboundMessage intruder = new WsInboundMessage(
                    WsInboundType.SEND_MESSAGE, convId, null, "Intruder!", "tmp-bad", null
            );
            sessionC.sendMessage(new TextMessage(objectMapper.writeValueAsString(intruder)));
            JsonNode errC = waitForEvent(inboxC, "ERROR");
            assertNotNull(errC);
            assertEquals("NOT_PARTICIPANT", errC.path("errorCode").asText());

            // 8. B marks conversation READ -> A receives RECEIPT_UPDATE with READ
            WsInboundMessage readMsg = new WsInboundMessage(WsInboundType.MARK_READ, convId, null, null, null, null);
            sessionB.sendMessage(new TextMessage(objectMapper.writeValueAsString(readMsg)));
            JsonNode receiptA = waitForEvent(inboxA, "RECEIPT_UPDATE");
            assertNotNull(receiptA);
            assertEquals("READ", receiptA.path("payload").path("status").asText());

            // 9. Reconnection test: close B, reconnect B, verify CONNECTED & PING/PONG
            sessionB.close();
            BlockingQueue<JsonNode> inboxB2 = new LinkedBlockingQueue<>();
            sessionB = connect(userB.token(), inboxB2);
            assertNotNull(waitForEvent(inboxB2, "CONNECTED"));
            assertTrue(sessionB.isOpen());
            sessionB.sendMessage(new TextMessage(objectMapper.writeValueAsString(
                    new WsInboundMessage(WsInboundType.PING, null, null, null, null, null)
            )));
            assertNotNull(waitForEvent(inboxB2, "PONG"));
        } finally {
            if (sessionA.isOpen()) sessionA.close();
            if (sessionB.isOpen()) sessionB.close();
            if (sessionC.isOpen()) sessionC.close();
        }
    }
}
