package com.chatconnect.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.Instant;

/**
 * Tracks per-user "Delete for Me" visibility so one participant can hide a message
 * without removing it for the other participant.
 */
@Entity
@Table(
        name = "message_deletions",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_msg_deletion_msg_user",
                columnNames = {"message_id", "user_id"}
        )
)
public class MessageDeletion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "message_id",
            nullable = false,
            foreignKey = @ForeignKey(name = "fk_msg_deletion_message")
    )
    private Message message;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "user_id",
            nullable = false,
            foreignKey = @ForeignKey(name = "fk_msg_deletion_user")
    )
    private User user;

    @Column(name = "deleted_at", nullable = false, updatable = false)
    private Instant deletedAt;

    public MessageDeletion() {
    }

    public MessageDeletion(Message message, User user) {
        this.message = message;
        this.user = user;
    }

    @PrePersist
    void onCreate() {
        if (this.deletedAt == null) {
            this.deletedAt = Instant.now();
        }
    }

    public Long getId() {
        return id;
    }

    public Message getMessage() {
        return message;
    }

    public User getUser() {
        return user;
    }

    public Instant getDeletedAt() {
        return deletedAt;
    }
}
