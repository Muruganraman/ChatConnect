-- ChatConnect MySQL 8.0 Schema
-- Strictly private one-to-one messaging database design.

CREATE DATABASE IF NOT EXISTS chatconnect
    CHARACTER SET utf8mb4
    COLLATE utf8mb4_unicode_ci;

USE chatconnect;

-- 1. Users
CREATE TABLE IF NOT EXISTS users (
    id              BIGINT          NOT NULL AUTO_INCREMENT,
    username        VARCHAR(50)     NOT NULL,
    email           VARCHAR(150)    NOT NULL,
    mobile_number   VARCHAR(20)     NOT NULL,
    password        VARCHAR(100)    NOT NULL,
    token_version   INT             NOT NULL DEFAULT 0,
    created_at      TIMESTAMP(3)    NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    last_seen       TIMESTAMP(3)    NULL DEFAULT NULL,
    avatar_url      VARCHAR(1024)   NULL DEFAULT NULL,
    bio             VARCHAR(200)    NULL DEFAULT NULL,
    fcm_token       VARCHAR(512)    NULL DEFAULT NULL,
    CONSTRAINT pk_users PRIMARY KEY (id),
    CONSTRAINT uk_users_username UNIQUE (username),
    CONSTRAINT uk_users_email UNIQUE (email),
    CONSTRAINT uk_users_mobile UNIQUE (mobile_number)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE INDEX idx_users_username ON users (username);
CREATE INDEX idx_users_mobile ON users (mobile_number);

-- 2. Private 1-to-1 Conversations
-- pair_key stores canonical "<min_user_id>:<max_user_id>" to guarantee at the DB level
-- that duplicate conversations between the same two users can never exist.
CREATE TABLE IF NOT EXISTS conversations (
    id              BIGINT          NOT NULL AUTO_INCREMENT,
    pair_key        VARCHAR(64)     NOT NULL,
    created_at           TIMESTAMP(3)    NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    disappearing_seconds INT             NOT NULL DEFAULT 0,
    CONSTRAINT pk_conversations PRIMARY KEY (id),
    CONSTRAINT uk_conversations_pair_key UNIQUE (pair_key)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 3. Conversation Participants
-- slot is constrained to {1, 2} with UNIQUE (conversation_id, slot), guaranteeing
-- at the DB level that a conversation can NEVER have more than two participants.
CREATE TABLE IF NOT EXISTS conversation_participants (
    id              BIGINT          NOT NULL AUTO_INCREMENT,
    conversation_id BIGINT          NOT NULL,
    user_id         BIGINT          NOT NULL,
    slot            TINYINT         NOT NULL,
    CONSTRAINT pk_conversation_participants PRIMARY KEY (id),
    CONSTRAINT uk_conv_participants_conv_user UNIQUE (conversation_id, user_id),
    CONSTRAINT uk_conv_participants_conv_slot UNIQUE (conversation_id, slot),
    CONSTRAINT chk_conv_participants_slot CHECK (slot IN (1, 2)),
    CONSTRAINT fk_conv_participants_conv FOREIGN KEY (conversation_id)
        REFERENCES conversations (id) ON DELETE CASCADE,
    CONSTRAINT fk_conv_participants_user FOREIGN KEY (user_id)
        REFERENCES users (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE INDEX idx_conv_participants_user ON conversation_participants (user_id);

-- 4. Private Messages
CREATE TABLE IF NOT EXISTS messages (
    id              BIGINT          NOT NULL AUTO_INCREMENT,
    conversation_id BIGINT          NOT NULL,
    sender_id       BIGINT          NOT NULL,
    content         TEXT            NOT NULL,
    message_type    VARCHAR(16)     NOT NULL DEFAULT 'TEXT',
    media_url       VARCHAR(1024)   NULL DEFAULT NULL,
    media_public_id VARCHAR(255)    NULL DEFAULT NULL,
    status              VARCHAR(16)     NOT NULL DEFAULT 'SENT',
    created_at          TIMESTAMP(3)    NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    reply_to_message_id BIGINT          NULL DEFAULT NULL,
    reply_preview       VARCHAR(200)    NULL DEFAULT NULL,
    edited_at           TIMESTAMP(3)    NULL DEFAULT NULL,
    pinned              BOOLEAN         NOT NULL DEFAULT FALSE,
    reactions           VARCHAR(1000)   NULL DEFAULT NULL,
    view_once           BOOLEAN         NOT NULL DEFAULT FALSE,
    view_once_opened    BOOLEAN         NOT NULL DEFAULT FALSE,
    expires_at          TIMESTAMP(3)    NULL DEFAULT NULL,
    CONSTRAINT pk_messages PRIMARY KEY (id),
    CONSTRAINT chk_messages_status CHECK (status IN ('SENT', 'DELIVERED', 'READ')),
    CONSTRAINT chk_messages_type CHECK (message_type IN ('TEXT', 'IMAGE', 'VIDEO', 'AUDIO', 'DOCUMENT', 'LOCATION')),
    CONSTRAINT fk_messages_conversation FOREIGN KEY (conversation_id)
        REFERENCES conversations (id) ON DELETE CASCADE,
    CONSTRAINT fk_messages_sender FOREIGN KEY (sender_id)
        REFERENCES users (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE INDEX idx_messages_conv_created ON messages (conversation_id, created_at DESC, id DESC);
CREATE INDEX idx_messages_conv_status_sender ON messages (conversation_id, status, sender_id);

-- 5. Blocked Users
CREATE TABLE IF NOT EXISTS blocked_users (
    id              BIGINT          NOT NULL AUTO_INCREMENT,
    blocker_id      BIGINT          NOT NULL,
    blocked_user_id BIGINT          NOT NULL,
    created_at      TIMESTAMP(3)    NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    CONSTRAINT pk_blocked_users PRIMARY KEY (id),
    CONSTRAINT uk_blocked_pair UNIQUE (blocker_id, blocked_user_id),
    CONSTRAINT chk_blocked_not_self CHECK (blocker_id <> blocked_user_id),
    CONSTRAINT fk_blocked_blocker FOREIGN KEY (blocker_id)
        REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT fk_blocked_target FOREIGN KEY (blocked_user_id)
        REFERENCES users (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE INDEX idx_blocked_blocker ON blocked_users (blocker_id);
CREATE INDEX idx_blocked_target ON blocked_users (blocked_user_id);

-- 6. Private 24-Hour Statuses (visible only to non-blocked 1-to-1 peers)
CREATE TABLE IF NOT EXISTS statuses (
    id               BIGINT         NOT NULL AUTO_INCREMENT,
    user_id          BIGINT         NOT NULL,
    status_type      VARCHAR(16)    NOT NULL DEFAULT 'TEXT',
    caption          VARCHAR(500)   NULL DEFAULT NULL,
    media_url        VARCHAR(1024)  NULL DEFAULT NULL,
    media_public_id  VARCHAR(255)   NULL DEFAULT NULL,
    background_color VARCHAR(16)    NULL DEFAULT '#1D4ED8',
    created_at       TIMESTAMP(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    expires_at       TIMESTAMP(3)   NOT NULL,
    CONSTRAINT pk_statuses PRIMARY KEY (id),
    CONSTRAINT fk_statuses_user FOREIGN KEY (user_id)
        REFERENCES users (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE INDEX idx_statuses_user_expires ON statuses (user_id, expires_at DESC);

-- 7. Status Views
CREATE TABLE IF NOT EXISTS status_views (
    id        BIGINT       NOT NULL AUTO_INCREMENT,
    status_id BIGINT       NOT NULL,
    viewer_id BIGINT       NOT NULL,
    viewed_at TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    CONSTRAINT pk_status_views PRIMARY KEY (id),
    CONSTRAINT uk_status_viewer UNIQUE (status_id, viewer_id),
    CONSTRAINT fk_status_views_status FOREIGN KEY (status_id)
        REFERENCES statuses (id) ON DELETE CASCADE,
    CONSTRAINT fk_status_views_viewer FOREIGN KEY (viewer_id)
        REFERENCES users (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 8. Stored Media Fallback (used when external Cloudinary upload is unconfigured/unavailable)
CREATE TABLE IF NOT EXISTS stored_media (
    id           VARCHAR(64)  NOT NULL,
    owner_id     BIGINT       NOT NULL,
    media_type   VARCHAR(16)  NOT NULL,
    content_type VARCHAR(120) NOT NULL,
    size_bytes   BIGINT       NOT NULL,
    data         LONGBLOB     NOT NULL,
    created_at   TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    CONSTRAINT pk_stored_media PRIMARY KEY (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 9. Per-User "Delete for Me" Message Visibility
CREATE TABLE IF NOT EXISTS message_deletions (
    id         BIGINT       NOT NULL AUTO_INCREMENT,
    message_id BIGINT       NOT NULL,
    user_id    BIGINT       NOT NULL,
    deleted_at TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    CONSTRAINT pk_message_deletions PRIMARY KEY (id),
    CONSTRAINT uk_msg_deletion_msg_user UNIQUE (message_id, user_id),
    CONSTRAINT fk_msg_deletion_message FOREIGN KEY (message_id)
        REFERENCES messages (id) ON DELETE CASCADE,
    CONSTRAINT fk_msg_deletion_user FOREIGN KEY (user_id)
        REFERENCES users (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 10. BCrypt-Hashed OTP Challenges (Forgot Password & Mobile Number Verification)
CREATE TABLE IF NOT EXISTS otp_verifications (
    id           BIGINT       NOT NULL AUTO_INCREMENT,
    user_id      BIGINT       NOT NULL,
    purpose      VARCHAR(32)  NOT NULL,
    target       VARCHAR(150) NOT NULL,
    otp_hash     VARCHAR(100) NOT NULL,
    attempts     INT          NOT NULL DEFAULT 0,
    max_attempts INT          NOT NULL DEFAULT 5,
    used         BOOLEAN      NOT NULL DEFAULT FALSE,
    expires_at   TIMESTAMP(3) NOT NULL,
    created_at   TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    CONSTRAINT pk_otp_verifications PRIMARY KEY (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 11. Starred Messages
CREATE TABLE IF NOT EXISTS starred_messages (
    id         BIGINT       NOT NULL AUTO_INCREMENT,
    message_id BIGINT       NOT NULL,
    user_id    BIGINT       NOT NULL,
    created_at TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    CONSTRAINT pk_starred_messages PRIMARY KEY (id),
    CONSTRAINT uk_starred_msg_user UNIQUE (message_id, user_id),
    CONSTRAINT fk_starred_message FOREIGN KEY (message_id)
        REFERENCES messages (id) ON DELETE CASCADE,
    CONSTRAINT fk_starred_user FOREIGN KEY (user_id)
        REFERENCES users (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
