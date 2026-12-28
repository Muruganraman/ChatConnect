package com.chatconnect.service;

import com.chatconnect.dto.media.MediaUploadResponse;
import com.chatconnect.entity.MessageType;
import com.chatconnect.exception.ApiException;
import com.chatconnect.exception.BadRequestException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.UUID;

/**
 * Signed server-side upload to Cloudinary using JDK 21 HttpClient (no extra SDK dependency).
 * Credentials remain strictly on the server via environment variables.
 */
@Service
public class CloudinaryService {

    private static final Logger log = LoggerFactory.getLogger(CloudinaryService.class);
    private static final long MAX_IMAGE_BYTES = 10L * 1024L * 1024L;
    private static final long MAX_VIDEO_BYTES = 25L * 1024L * 1024L;
    private static final String FOLDER = "chellam_media";

    @Value("${app.cloudinary.cloud-name:}")
    private String cloudName;

    @Value("${app.cloudinary.api-key:}")
    private String apiKey;

    @Value("${app.cloudinary.api-secret:}")
    private String apiSecret;

    private final ObjectMapper objectMapper;
    private final HttpClient httpClient = HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_1_1)
            .connectTimeout(Duration.ofSeconds(15))
            .build();

    public CloudinaryService(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public MediaUploadResponse uploadMedia(MultipartFile file, Long userId) {
        if (cloudName == null || cloudName.isBlank()
                || apiKey == null || apiKey.isBlank()
                || apiSecret == null || apiSecret.isBlank()) {
            throw new ApiException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "MEDIA_NOT_CONFIGURED",
                    "Media storage is not configured on the server yet."
            );
        }

        if (file == null || file.isEmpty()) {
            throw new BadRequestException("EMPTY_FILE", "Please select a photo or video to upload.");
        }

        String contentType = file.getContentType() == null ? "" : file.getContentType().toLowerCase();
        boolean isImage = contentType.startsWith("image/");
        boolean isVideo = contentType.startsWith("video/");
        if (!isImage && !isVideo) {
            throw new BadRequestException("INVALID_MEDIA_TYPE", "Only image and video files are supported.");
        }

        long maxBytes = isImage ? MAX_IMAGE_BYTES : MAX_VIDEO_BYTES;
        if (file.getSize() > maxBytes) {
            throw new BadRequestException(
                    "FILE_TOO_LARGE",
                    isImage ? "Photos must be under 10 MB." : "Videos must be under 25 MB."
            );
        }

        String resourceType = isImage ? "image" : "video";
        long timestamp = Instant.now().getEpochSecond();
        String folder = FOLDER + "/u_" + userId;
        String stringToSign = "folder=" + folder + "&timestamp=" + timestamp + apiSecret.trim();
        String signature = sha1Hex(stringToSign);

        try {
            String boundary = "----ChellamBoundary" + UUID.randomUUID().toString().replace("-", "");
            byte[] fileBytes = file.getBytes();
            String safeFilename = sanitizeFilename(file.getOriginalFilename(), isImage ? "photo.jpg" : "video.mp4");

            ByteArrayOutputStream body = new ByteArrayOutputStream();
            writeTextField(body, boundary, "api_key", apiKey.trim());
            writeTextField(body, boundary, "timestamp", String.valueOf(timestamp));
            writeTextField(body, boundary, "folder", folder);
            writeTextField(body, boundary, "signature", signature);
            writeFileField(body, boundary, "file", safeFilename, contentType, fileBytes);
            body.write(("--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));

            String endpoint = "https://api.cloudinary.com/v1_1/" + cloudName.trim() + "/" + resourceType + "/upload";
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(endpoint))
                    .timeout(Duration.ofSeconds(60))
                    .header("User-Agent", "ChellamBackend/1.1.1")
                    .header("Accept", "application/json")
                    .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                    .POST(HttpRequest.BodyPublishers.ofByteArray(body.toByteArray()))
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                String cldHeader = response.headers().firstValue("X-Cld-Error").orElse("");
                String safeReason = !cldHeader.isBlank() ? cldHeader : extractErrorReason(response.body());
                log.warn("Cloudinary upload failed with status={} reason={}", response.statusCode(), safeReason);
                throw new ApiException(
                        HttpStatus.BAD_GATEWAY,
                        "UPLOAD_FAILED",
                        "Upload failed (" + response.statusCode() + "): " + safeReason
                );
            }

            JsonNode json = objectMapper.readTree(response.body());
            String secureUrl = json.path("secure_url").asText();
            String publicId = json.path("public_id").asText();
            long bytes = json.path("bytes").asLong(file.getSize());
            if (secureUrl == null || secureUrl.isBlank()) {
                throw new ApiException(HttpStatus.BAD_GATEWAY, "UPLOAD_FAILED", "Upload succeeded without URL.");
            }
            return new MediaUploadResponse(
                    secureUrl,
                    publicId,
                    isImage ? MessageType.IMAGE : MessageType.VIDEO,
                    bytes
            );
        } catch (ApiException ex) {
            throw ex;
        } catch (Exception ex) {
            log.warn("Cloudinary upload exception type={}", ex.getClass().getSimpleName());
            throw new ApiException(HttpStatus.BAD_GATEWAY, "UPLOAD_FAILED", "Media upload failed. Please try again.");
        }
    }

    private void writeTextField(ByteArrayOutputStream out, String boundary, String name, String value) throws Exception {
        String part = "--" + boundary + "\r\n"
                + "Content-Disposition: form-data; name=\"" + name + "\"\r\n\r\n"
                + value + "\r\n";
        out.write(part.getBytes(StandardCharsets.UTF_8));
    }

    private void writeFileField(ByteArrayOutputStream out, String boundary, String name,
                                String filename, String contentType, byte[] data) throws Exception {
        String header = "--" + boundary + "\r\n"
                + "Content-Disposition: form-data; name=\"" + name + "\"; filename=\"" + filename + "\"\r\n"
                + "Content-Type: " + contentType + "\r\n\r\n";
        out.write(header.getBytes(StandardCharsets.UTF_8));
        out.write(data);
        out.write("\r\n".getBytes(StandardCharsets.UTF_8));
    }

    private String extractErrorReason(String responseBody) {
        if (responseBody == null || responseBody.isBlank()) {
            return "Unknown Cloudinary error.";
        }
        try {
            JsonNode err = objectMapper.readTree(responseBody).path("error").path("message");
            if (!err.isMissingNode() && !err.asText().isBlank()) {
                String msg = err.asText();
                return msg.length() > 140 ? msg.substring(0, 140) : msg;
            }
        } catch (Exception ignored) {
            // Fall through to generic message
        }
        return "Check CLOUDINARY credentials on server.";
    }

    private String sanitizeFilename(String raw, String fallback) {
        if (raw == null || raw.isBlank()) return fallback;
        String clean = raw.replaceAll("[^a-zA-Z0-9._-]", "_");
        return clean.isBlank() ? fallback : clean;
    }

    private String sha1Hex(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-1");
            byte[] digest = md.digest(input.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (Exception ex) {
            throw new IllegalStateException("SHA-1 algorithm unavailable.", ex);
        }
    }
}
