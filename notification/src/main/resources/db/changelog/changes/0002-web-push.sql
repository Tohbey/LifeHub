--liquibase formatted sql

-- Phase 4: browser push (Web Push with VAPID). One row per browser a user turned push on in.

--changeset notification:0002-1
CREATE TABLE push_subscriptions (
    id           BINARY(16)   NOT NULL,
    user_id      BINARY(16)   NOT NULL,
    endpoint     VARCHAR(500) NOT NULL COMMENT 'The push service URL for this browser',
    p256dh       VARCHAR(100) NOT NULL COMMENT 'Browser public key, base64url',
    auth         VARCHAR(50)  NOT NULL COMMENT 'Browser auth secret, base64url',
    user_agent   VARCHAR(200) NULL,
    created_at   DATETIME(6)  NOT NULL,
    last_used_at DATETIME(6)  NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_push_subscriptions_endpoint (endpoint),
    INDEX idx_push_subscriptions_user (user_id, created_at)
);
--rollback DROP TABLE push_subscriptions;

--changeset notification:0002-2
ALTER TABLE notification_preferences ADD COLUMN push BOOLEAN NOT NULL DEFAULT FALSE;
--rollback ALTER TABLE notification_preferences DROP COLUMN push;
