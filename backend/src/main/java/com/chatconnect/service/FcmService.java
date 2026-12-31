package com.chatconnect.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.Signature;
import java.security.spec.PKCS8EncodedKeySpec;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/**
 * Pure JDK 21 Firebase Cloud Messaging (HTTP v1) sender — zero external SDK dependencies.
 * Reads credentials from Render Secret File (/etc/secrets/firebase-service-account.json
 * or /etc/secrets/firebase_service_account.json) or FIREBASE_SERVICE_ACCOUNT_JSON env var.
 */
@Service
public class FcmService {

    private static final Logger log = LoggerFactory.getLogger(FcmService.class);
    private static final String FCM_SCOPE = "https://www.googleapis.com/auth/firebase.messaging";
    private static final String TOKEN_URI = "https://oauth2.googleapis.com/token";
    private static final List<String> SECRET_PATHS = List.of(
            "/etc/secrets/firebase-service-account.json",
            "/etc/secrets/firebase_service_account.json"
    );

    private final ObjectMapper objectMapper;
    private final HttpClient httpClient = HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_1_1)
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    @Value("${FIREBASE_SERVICE_ACCOUNT_JSON:}")
    private String envServiceAccountJson;

    private volatile String projectId;
    private volatile String clientEmail;
    private volatile PrivateKey privateKey;
    private volatile boolean initialized = false;
    private volatile boolean available = false;

    private volatile String cachedAccessToken;
    private volatile Instant tokenExpiresAt = Instant.EPOCH;

    public FcmService(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    private synchronized void ensureInitialized() {
        if (initialized) {
            return;
        }
        initialized = true;
        try {
            String rawJson = null;
            for (String p : SECRET_PATHS) {
                Path path = Path.of(p);
                if (Files.exists(path)) {
                    rawJson = Files.readString(path, StandardCharsets.UTF_8);
                    log.info("Loaded Firebase service account from secret file: {}", p);
                    break;
                }
            }
            if ((rawJson == null || rawJson.isBlank()) && envServiceAccountJson != null && !envServiceAccountJson.isBlank()) {
                rawJson = envServiceAccountJson.trim();
                log.info("Loaded Firebase service account from environment variable.");
            }
            if (rawJson == null || rawJson.isBlank()) {
                log.info("Firebase service account not configured; FCM push notifications disabled.");
                return;
            }
            JsonNode root = objectMapper.readTree(rawJson);
            this.projectId = root.path("project_id").asText(null);
            this.clientEmail = root.path("client_email").asText(null);
            String pem = root.path("private_key").asText(null);
            if (projectId == null || clientEmail == null || pem == null) {
                log.warn("Firebase service account JSON missing required fields.");
                return;
            }
            this.privateKey = parsePkcs8PrivateKey(pem);
            this.available = true;
            log.info("FCM HTTP v1 push notifications ENABLED for project={}", projectId);
        } catch (Exception ex) {
            log.warn("Failed to initialize FCM service type={}", ex.getClass().getSimpleName());
        }
    }

    public void sendMessageNotificationAsync(String fcmToken, String senderName, String previewText, Long conversationId) {
        if (fcmToken == null || fcmToken.isBlank()) {
            return;
        }
        CompletableFuture.runAsync(() -> {
            ensureInitialized();
            if (!available) return;
            String body = previewText == null ? "New message" : previewText;
            if (body.length() > 140) body = body.substring(0, 140) + "...";
            Map<String, String> data = new LinkedHashMap<>();
            data.put("type", "NEW_MESSAGE");
            data.put("conversationId", String.valueOf(conversationId));
            data.put("senderName", senderName == null ? "Chellam" : senderName);
            data.put("body", body);
            sendFcm(fcmToken, senderName == null ? "Chellam" : senderName, body, "chellam_messages", data);
        });
    }

    public void sendIncomingCallNotificationAsync(String fcmToken, String callerName, String callType, Long conversationId, String callId) {
        if (fcmToken == null || fcmToken.isBlank()) {
            return;
        }
        CompletableFuture.runAsync(() -> {
            ensureInitialized();
            if (!available) return;
            String label = "VIDEO".equalsIgnoreCase(callType) ? "Incoming Video Call" : "Incoming Voice Call";
            String title = callerName == null || callerName.isBlank() ? "Chellam" : callerName;
            Map<String, String> data = new LinkedHashMap<>();
            data.put("type", "INCOMING_CALL");
            data.put("conversationId", String.valueOf(conversationId));
            data.put("callerName", title);
            data.put("callType", callType == null ? "AUDIO" : callType);
            data.put("callId", callId == null ? "" : callId);
            sendFcm(fcmToken, title, label, "chellam_calls", data);
        });
    }

    private void sendFcm(String token, String title, String body, String channelId, Map<String, String> data) {
        try {
            String accessToken = getAccessToken();
            if (accessToken == null) return;

            Map<String, Object> androidNotification = Map.of(
                    "channel_id", channelId,
                    "sound", "default",
                    "default_vibrate_timings", true
            );
            Map<String, Object> android = Map.of(
                    "priority", "HIGH",
                    "notification", androidNotification
            );
            Map<String, Object> notification = Map.of(
                    "title", title,
                    "body", body
            );
            Map<String, Object> message = new LinkedHashMap<>();
            message.put("token", token.trim());
            message.put("notification", notification);
            message.put("data", data);
            message.put("android", android);

            String payload = objectMapper.writeValueAsString(Map.of("message", message));
            String url = "https://fcm.googleapis.com/v1/projects/" + projectId + "/messages:send";
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .timeout(Duration.ofSeconds(15))
                    .header("Authorization", "Bearer " + accessToken)
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(payload))
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                log.warn("FCM send returned status={}", response.statusCode());
            }
        } catch (Exception ex) {
            log.warn("FCM send error type={}", ex.getClass().getSimpleName());
        }
    }

    private synchronized String getAccessToken() {
        Instant now = Instant.now();
        if (cachedAccessToken != null && now.isBefore(tokenExpiresAt.minusSeconds(300))) {
            return cachedAccessToken;
        }
        try {
            long epoch = now.getEpochSecond();
            String headerJson = "{\"alg\":\"RS256\",\"typ\":\"JWT\"}";
            Map<String, Object> claims = new LinkedHashMap<>();
            claims.put("iss", clientEmail);
            claims.put("scope", FCM_SCOPE);
            claims.put("aud", TOKEN_URI);
            claims.put("iat", epoch);
            claims.put("exp", epoch + 3600);
            String claimsJson = objectMapper.writeValueAsString(claims);

            Base64.Encoder b64Url = Base64.getUrlEncoder().withoutPadding();
            String signingInput = b64Url.encodeToString(headerJson.getBytes(StandardCharsets.UTF_8))
                    + "." + b64Url.encodeToString(claimsJson.getBytes(StandardCharsets.UTF_8));

            Signature sig = Signature.getInstance("SHA256withRSA");
            sig.initSign(privateKey);
            sig.update(signingInput.getBytes(StandardCharsets.UTF_8));
            String assertion = signingInput + "." + b64Url.encodeToString(sig.sign());

            String form = "grant_type=" + URLEncoder.encode("urn:ietf:params:oauth:grant-type:jwt-bearer", StandardCharsets.UTF_8)
                    + "&assertion=" + URLEncoder.encode(assertion, StandardCharsets.UTF_8);

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(TOKEN_URI))
                    .timeout(Duration.ofSeconds(15))
                    .header("Content-Type", "application/x-www-form-urlencoded")
                    .POST(HttpRequest.BodyPublishers.ofString(form))
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                log.warn("Google OAuth2 token exchange failed status={}", response.statusCode());
                return null;
            }
            JsonNode json = objectMapper.readTree(response.body());
            String token = json.path("access_token").asText(null);
            long expiresIn = json.path("expires_in").asLong(3600);
            this.cachedAccessToken = token;
            this.tokenExpiresAt = Instant.now().plusSeconds(expiresIn);
            return token;
        } catch (Exception ex) {
            log.warn("Google OAuth2 token error type={}", ex.getClass().getSimpleName());
            return null;
        }
    }

    private PrivateKey parsePkcs8PrivateKey(String pem) throws Exception {
        String clean = pem
                .replace("-----BEGIN PRIVATE KEY-----", "")
                .replace("-----END PRIVATE KEY-----", "")
                .replace("\\n", "")
                .replaceAll("\\s+", "");
        byte[] decoded = Base64.getDecoder().decode(clean);
        PKCS8EncodedKeySpec spec = new PKCS8EncodedKeySpec(decoded);
        return KeyFactory.getInstance("RSA").generatePrivate(spec);
    }
}
