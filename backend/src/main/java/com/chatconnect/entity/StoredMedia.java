package com.chatconnect.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Lob;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.Instant;

/**
 * Fallback media storage inside MySQL/TiDB Cloud (used when external Cloudinary upload
 * is unconfigured or unavailable) so photos, short videos, and 24h statuses always work.
 */
@Entity
@Table(name = "stored_media")
public class StoredMedia {

    @Id
    @Column(length = 64, nullable = false)
    private String id;

    @Column(name = "owner_id", nullable = false)
    private Long ownerId;

    @Enumerated(EnumType.STRING)
    @Column(name = "media_type", nullable = false, length = 16)
    private MessageType mediaType;

    @Column(name = "content_type", nullable = false, length = 120)
    private String contentType;

    @Column(name = "size_bytes", nullable = false)
    private long sizeBytes;

    @Lob
    @Column(name = "data", nullable = false, columnDefinition = "LONGBLOB")
    private byte[] data;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    public StoredMedia() {
    }

    public StoredMedia(String id, Long ownerId, MessageType mediaType, String contentType, long sizeBytes, byte[] data) {
        this.id = id;
        this.ownerId = ownerId;
        this.mediaType = mediaType;
        this.contentType = contentType;
        this.sizeBytes = sizeBytes;
        this.data = data;
    }

    @PrePersist
    void onCreate() {
        if (this.createdAt == null) {
            this.createdAt = Instant.now();
        }
    }

    public String getId() {
        return id;
    }

    public Long getOwnerId() {
        return ownerId;
    }

    public MessageType getMediaType() {
        return mediaType;
    }

    public String getContentType() {
        return contentType;
    }

    public long getSizeBytes() {
        return sizeBytes;
    }

    public byte[] getData() {
        return data;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
