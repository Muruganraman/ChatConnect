package com.chatconnect.controller;

import com.chatconnect.dto.ApiResponse;
import com.chatconnect.dto.media.MediaUploadResponse;
import com.chatconnect.entity.MessageType;
import com.chatconnect.entity.StoredMedia;
import com.chatconnect.exception.BadRequestException;
import com.chatconnect.exception.ResourceNotFoundException;
import com.chatconnect.repository.StoredMediaRepository;
import com.chatconnect.security.SecurityUtils;
import com.chatconnect.service.CloudinaryService;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.time.Duration;
import java.util.UUID;

@RestController
@RequestMapping("/api/media")
public class MediaController {

    private static final Logger log = LoggerFactory.getLogger(MediaController.class);
    private static final long MAX_DB_FALLBACK_BYTES = 12L * 1024L * 1024L;

    private final CloudinaryService cloudinaryService;
    private final StoredMediaRepository storedMediaRepository;

    public MediaController(CloudinaryService cloudinaryService,
                           StoredMediaRepository storedMediaRepository) {
        this.cloudinaryService = cloudinaryService;
        this.storedMediaRepository = storedMediaRepository;
    }

    @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ApiResponse<MediaUploadResponse>> upload(
            @RequestParam("file") MultipartFile file,
            HttpServletRequest request) {
        Long currentUserId = SecurityUtils.getCurrentUserId();
        if (file == null || file.isEmpty()) {
            throw new BadRequestException("EMPTY_FILE", "Please select a photo or video to upload.");
        }

        String contentType = file.getContentType() == null ? "" : file.getContentType().toLowerCase();
        boolean isImage = contentType.startsWith("image/");
        boolean isVideo = contentType.startsWith("video/");
        boolean isAudio = contentType.startsWith("audio/");
        boolean isDocument = contentType.startsWith("application/pdf")
                || contentType.startsWith("application/zip")
                || contentType.startsWith("application/msword")
                || contentType.startsWith("application/vnd.")
                || contentType.startsWith("text/")
                || contentType.equals("application/octet-stream");
        if (!isImage && !isVideo && !isAudio && !isDocument) {
            throw new BadRequestException("INVALID_MEDIA_TYPE", "File type not supported.");
        }

        // Primary: try Cloudinary for photo/video (supports larger videos & CDN optimization).
        if (isImage || isVideo) {
            try {
                MediaUploadResponse result = cloudinaryService.uploadMedia(file, currentUserId);
                return ResponseEntity.ok(ApiResponse.ok("Media uploaded.", result));
            } catch (Exception ex) {
                log.warn("Cloudinary unavailable ({}); attempting TiDB fallback storage.", ex.getClass().getSimpleName());
            }
        }

        // Automatic Fallback: store inside TiDB Cloud / MySQL (up to 12 MB) so uploads ALWAYS work.
        if (file.getSize() > MAX_DB_FALLBACK_BYTES) {
            throw new BadRequestException(
                    "FILE_TOO_LARGE",
                    "Video is over 12 MB for direct storage. Try a shorter clip or fix Cloudinary keys."
            );
        }

        try {
            byte[] bytes = file.getBytes();
            String id = UUID.randomUUID().toString().replace("-", "") + UUID.randomUUID().toString().replace("-", "").substring(0, 8);
            MessageType mediaType = isImage ? MessageType.IMAGE
                    : (isAudio ? MessageType.AUDIO
                    : (isVideo ? MessageType.VIDEO : MessageType.DOCUMENT));
            storedMediaRepository.save(new StoredMedia(id, currentUserId, mediaType, contentType, bytes.length, bytes));

            String baseUrl = resolvePublicBaseUrl(request);
            String url = baseUrl + "/api/media/files/" + id;
            MediaUploadResponse fallbackResponse = new MediaUploadResponse(url, "db:" + id, mediaType, bytes.length);
            return ResponseEntity.ok(ApiResponse.ok("Media uploaded.", fallbackResponse));
        } catch (Exception ex) {
            log.error("Fallback media storage failed type={}", ex.getClass().getSimpleName());
            throw new BadRequestException("UPLOAD_FAILED", "Could not save media. Please try a smaller file.");
        }
    }

    @GetMapping("/files/{id}")
    public ResponseEntity<byte[]> getFile(@PathVariable("id") String id) {
        StoredMedia media = storedMediaRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Media not found."));

        MediaType mediaType;
        try {
            mediaType = MediaType.parseMediaType(media.getContentType());
        } catch (Exception ex) {
            mediaType = MediaType.APPLICATION_OCTET_STREAM;
        }

        return ResponseEntity.ok()
                .contentType(mediaType)
                .cacheControl(CacheControl.maxAge(Duration.ofDays(365)).cachePublic().immutable())
                .header(HttpHeaders.ACCEPT_RANGES, "bytes")
                .body(media.getData());
    }

    private String resolvePublicBaseUrl(HttpServletRequest request) {
        String forwardedProto = request.getHeader("X-Forwarded-Proto");
        String forwardedHost = request.getHeader("X-Forwarded-Host");
        String scheme = (forwardedProto != null && !forwardedProto.isBlank())
                ? forwardedProto.split(",")[0].trim()
                : request.getScheme();
        String host = (forwardedHost != null && !forwardedHost.isBlank())
                ? forwardedHost.split(",")[0].trim()
                : request.getHeader("Host");
        if (host == null || host.isBlank()) {
            host = request.getServerName() + ":" + request.getServerPort();
        }
        // Force HTTPS on public Render host so Android release & Coil always use TLS.
        if (host.endsWith(".onrender.com")) {
            scheme = "https";
        }
        return scheme + "://" + host;
    }
}
