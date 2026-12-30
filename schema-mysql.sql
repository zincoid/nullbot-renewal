-- =============================================
-- NullBot Database Schema (MySQL)
-- Mirrors core/src/main/resources/schema/schema-sqlite.sql.
-- Applied manually.
-- Engine: InnoDB, Charset: utf8mb4
-- =============================================

CREATE DATABASE IF NOT EXISTS nullbot_renewal DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
USE nullbot_renewal;

-- =============================================
-- 1. Config Table
-- =============================================
CREATE TABLE IF NOT EXISTS `config` (
    `key`           VARCHAR(128)    NOT NULL    COMMENT 'Configuration key',
    `value`         TEXT            NULL        COMMENT 'Configuration value',
    `updated_at`    DATETIME(3)     NOT NULL    COMMENT 'Updated at',
    PRIMARY KEY (`key`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='Config table';

-- =============================================
-- 2. User Identity Table
-- =============================================
CREATE TABLE IF NOT EXISTS `user_identity` (
    `id`                      VARCHAR(64)  NOT NULL                 COMMENT 'Platform user id',
    `name`                    VARCHAR(256) NOT NULL                 COMMENT 'User nickname',
    `access`                  TINYINT      NOT NULL DEFAULT 0       COMMENT 'Access level: -2=BANNED, -1=RESTRICTED, 0=NORMAL, 1=MANAGER, 2=ADMIN',
    `private_cmd_enabled`     BOOLEAN      NOT NULL DEFAULT FALSE   COMMENT 'Whether private commands are enabled',
    `private_ai_chat_enabled` BOOLEAN      NOT NULL DEFAULT FALSE   COMMENT 'Whether private AI chat is enabled',
    PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='User identity table';

-- =============================================
-- 3. User Setting Table
-- =============================================
CREATE TABLE IF NOT EXISTS `user_setting` (
    `user_id`                            VARCHAR(64) NOT NULL                 COMMENT 'Platform user id',
    `private_ai_prompt`                  TEXT        NULL                     COMMENT 'Private chat system prompt, blank uses the global prompt',
    `private_ai_effort`                  TINYINT     NOT NULL DEFAULT 3       COMMENT 'AI reasoning effort: 0=MINIMAL, 1=LOW, 2=MEDIUM, 3=HIGH, 4=XHIGH, 5=MAX, 6=ULTRA',
    `private_ai_injection_guard_enabled` BOOLEAN     NOT NULL DEFAULT TRUE    COMMENT 'Anti prompt injection',
    `private_ai_episodic_memory_enabled` BOOLEAN     NOT NULL DEFAULT FALSE   COMMENT 'Episodic memory enabled',
    `private_ai_semantic_memory_enabled` BOOLEAN     NOT NULL DEFAULT FALSE   COMMENT 'Semantic memory enabled',
    PRIMARY KEY (`user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='User setting table';

-- =============================================
-- 4. Group Identity Table
-- =============================================
CREATE TABLE IF NOT EXISTS `group_identity` (
    `id`              VARCHAR(64)  NOT NULL                 COMMENT 'Platform group id',
    `name`            VARCHAR(256) NOT NULL                 COMMENT 'Group name',
    `access`          TINYINT      NOT NULL DEFAULT 0       COMMENT 'Access level: -2=BANNED, -1=RESTRICTED, 0=NORMAL, 1=MANAGER, 2=ADMIN',
    `cmd_enabled`     BOOLEAN      NOT NULL DEFAULT FALSE   COMMENT 'Whether commands are enabled',
    `ai_chat_enabled` BOOLEAN      NOT NULL DEFAULT FALSE   COMMENT 'Whether AI chat is enabled',
    PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='Group identity table';

-- =============================================
-- 5. Group Setting Table
-- =============================================
CREATE TABLE IF NOT EXISTS `group_setting` (
    `group_id`                   VARCHAR(64) NOT NULL                 COMMENT 'Platform group id',
    `language`                   TINYINT     NOT NULL DEFAULT 0       COMMENT 'Reply language: 0=AUTO, 1=ZH, 2=EN',
    `join_notice_enabled`        BOOLEAN     NOT NULL DEFAULT FALSE   COMMENT 'Join notice enabled',
    `leave_notice_enabled`       BOOLEAN     NOT NULL DEFAULT FALSE   COMMENT 'Leave notice enabled',
    `anti_recall_enabled`        BOOLEAN     NOT NULL DEFAULT FALSE   COMMENT 'Anti-recall enabled',
    `limit_enabled`              BOOLEAN     NOT NULL DEFAULT TRUE    COMMENT 'Rate limit enabled',
    `limit_scope`                TINYINT     NOT NULL DEFAULT 0       COMMENT 'Rate limit scope: 0=USER, 1=GROUP, 2=FUNC',
    `limit_capacity`             INT         NOT NULL DEFAULT 5       COMMENT 'Rate limit capacity',
    `limit_refill`               INT         NOT NULL DEFAULT 2       COMMENT 'Rate limit refill amount',
    `limit_interval`             INT         NOT NULL DEFAULT 1       COMMENT 'Rate limit refill interval in minutes',
    `ai_prompt`                  TEXT        NULL                     COMMENT 'Group system prompt, blank uses the global prompt',
    `ai_effort`                  TINYINT     NOT NULL DEFAULT 3       COMMENT 'AI reasoning effort: 0=MINIMAL, 1=LOW, 2=MEDIUM, 3=HIGH, 4=XHIGH, 5=MAX, 6=ULTRA',
    `ai_injection_guard_enabled` BOOLEAN     NOT NULL DEFAULT TRUE    COMMENT 'Anti prompt injection',
    `ai_episodic_memory_enabled` BOOLEAN     NOT NULL DEFAULT FALSE   COMMENT 'Episodic memory enabled',
    `ai_semantic_memory_enabled` BOOLEAN     NOT NULL DEFAULT FALSE   COMMENT 'Semantic memory enabled',
    `ai_auto_chat_enabled`       BOOLEAN     NOT NULL DEFAULT FALSE   COMMENT 'AI auto chat enabled',
    `ai_auto_chat_frequency`     DOUBLE      NOT NULL DEFAULT 0.001   COMMENT 'AI auto chat probability per message (0..1)',
    PRIMARY KEY (`group_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='Group setting table';

-- =============================================
-- 6. Group Keyword Table
-- =============================================
CREATE TABLE IF NOT EXISTS `group_keyword` (
    `id`            BIGINT          NOT NULL AUTO_INCREMENT  COMMENT 'Primary key',
    `group_id`      VARCHAR(64)     NOT NULL                 COMMENT 'Platform group id',
    `keyword`       VARCHAR(128)    NOT NULL                 COMMENT 'Keyword to match',
    `cmd`           VARCHAR(128)    NOT NULL                 COMMENT 'Command name to dispatch',
    `args`          JSON            NOT NULL                 COMMENT 'Command arguments (JSON array, [] when empty)',
    `enabled`       BOOLEAN         NOT NULL DEFAULT TRUE    COMMENT 'Rule enabled',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_group_keyword_match` (`group_id`, `keyword`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='Group keyword rule table';

-- =============================================
-- 7. Command Disable Table
-- =============================================
CREATE TABLE IF NOT EXISTS `cmd_disable` (
    `id`            BIGINT          NOT NULL AUTO_INCREMENT  COMMENT 'Primary key',
    `chat_type`     TINYINT         NOT NULL                 COMMENT 'Chat type: 0=group, 1=private',
    `target_id`     VARCHAR(64)     NOT NULL                 COMMENT 'Group id or private user id',
    `user_id`       VARCHAR(64)     NOT NULL                 COMMENT 'Restricted user id or * for the whole group',
    `cmd`           VARCHAR(128)    NOT NULL                 COMMENT 'Command canonical name',
    `expires_at`    DATETIME(3)     NULL                     COMMENT 'Expiry time or NULL for a permanent rule',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_cmd_disable_scope` (`chat_type`, `target_id`, `cmd`, `user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='Command disable rule table';

-- =============================================
-- 8. File Table
-- =============================================
CREATE TABLE IF NOT EXISTS `file` (
    `id`            BIGINT          NOT NULL AUTO_INCREMENT  COMMENT 'Primary key',
    `user_id`       VARCHAR(64)     NULL                     COMMENT 'Platform user id, NULL for console uploads',
    `original`      VARCHAR(256)    NOT NULL                 COMMENT 'Editable display name',
    `stored`        VARCHAR(256)    NOT NULL                 COMMENT 'Host-generated filename on disk',
    `description`   VARCHAR(256)    NULL                     COMMENT 'File description',
    `size`          BIGINT          NOT NULL                 COMMENT 'File size in bytes',
    `type`          TINYINT         NOT NULL                 COMMENT 'Business type: 0=IMAGE, 1=VIDEO, 2=AUDIO, 3=MEME',
    `created_at`    DATETIME(3)     NOT NULL                 COMMENT 'Collected at',
    PRIMARY KEY (`id`),
    KEY `idx_file_type` (`type`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='Collected file table';

-- =============================================
-- 9. Message Table
-- =============================================
CREATE TABLE IF NOT EXISTS `message` (
    `id`            BIGINT          NOT NULL AUTO_INCREMENT  COMMENT 'Primary key',
    `chat_type`     TINYINT         NOT NULL                 COMMENT 'Chat type: 0=group, 1=private',
    `target_id`     VARCHAR(64)     NOT NULL                 COMMENT 'Group id or private user id',
    `external_id`   VARCHAR(64)     NOT NULL                 COMMENT 'Platform message id or event id',
    `sender_id`     VARCHAR(64)     NOT NULL                 COMMENT 'Sender platform user id',
    `sender_name`   VARCHAR(256)    NOT NULL                 COMMENT 'Sender name at the time of the message',
    `role`          TINYINT         NOT NULL                 COMMENT 'Message role: 0=USER, 1=ASSISTANT',
    `status`        TINYINT         NOT NULL DEFAULT 0       COMMENT 'Message status: 0=UNREAD, 1=READ, 2=COMPACTED',
    `content`       TEXT            NOT NULL                 COMMENT 'Text content',
    `reasoning`     TEXT            NULL                     COMMENT 'Assistant reasoning content for thinking models',
    `created_at`    DATETIME(3)     NOT NULL                 COMMENT 'Created at',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_message_chat_external` (`chat_type`, `target_id`, `external_id`),
    KEY `idx_message_chat_created` (`chat_type`, `target_id`, `created_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='Chat message table';

-- =============================================
-- 10. Attachment Table
-- =============================================
CREATE TABLE IF NOT EXISTS `attachment` (
    `id`            BIGINT          NOT NULL AUTO_INCREMENT  COMMENT 'Primary key',
    `message_id`    BIGINT          NOT NULL                 COMMENT 'Owning message id',
    `original`      VARCHAR(256)    NOT NULL                 COMMENT 'Original filename',
    `stored`        VARCHAR(256)    NOT NULL                 COMMENT 'Stored flat filename',
    `size`          BIGINT          NOT NULL                 COMMENT 'File size in bytes',
    `created_at`    DATETIME(3)     NOT NULL                 COMMENT 'Created at',
    PRIMARY KEY (`id`),
    KEY `idx_attachment_message_id` (`message_id`),
    CONSTRAINT `fk_attachment_message` FOREIGN KEY (`message_id`) REFERENCES `message` (`id`) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='Chat attachment table';

-- =============================================
-- 11. Quote Table
-- =============================================
CREATE TABLE IF NOT EXISTS `quote` (
    `id`            BIGINT          NOT NULL AUTO_INCREMENT  COMMENT 'Primary key',
    `author_id`     VARCHAR(64)     NOT NULL                 COMMENT 'Author platform user id',
    `author_name`   VARCHAR(256)    NOT NULL                 COMMENT 'Author name at collection time',
    `text`          TEXT            NOT NULL                 COMMENT 'Quote content',
    `created_at`    DATETIME(3)     NOT NULL                 COMMENT 'Collected at',
    PRIMARY KEY (`id`),
    KEY `idx_quote_author_id` (`author_id`),
    KEY `idx_quote_created_at` (`created_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='Quote table';

-- =============================================
-- 12. Episodic Memory Table
-- =============================================
CREATE TABLE IF NOT EXISTS `episodic_memory` (
    `id`            BIGINT          NOT NULL AUTO_INCREMENT  COMMENT 'Primary key',
    `chat_type`     TINYINT         NOT NULL                 COMMENT 'Chat type: 0=group, 1=private',
    `target_id`     VARCHAR(64)     NOT NULL                 COMMENT 'Group id or private user id',
    `content`       TEXT            NOT NULL                 COMMENT 'Rolling chat summary',
    `created_at`    DATETIME(3)     NOT NULL                 COMMENT 'Created at',
    `updated_at`    DATETIME(3)     NOT NULL                 COMMENT 'Updated at',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_episodic_memory_chat` (`chat_type`, `target_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='Episodic memory table';

-- =============================================
-- 13. Semantic Memory Table
-- =============================================
CREATE TABLE IF NOT EXISTS `semantic_memory` (
    `id`            BIGINT          NOT NULL AUTO_INCREMENT  COMMENT 'Primary key',
    `chat_type`     TINYINT         NOT NULL                 COMMENT 'Chat type: 0=group, 1=private',
    `target_id`     VARCHAR(64)     NOT NULL                 COMMENT 'Group id or private user id',
    `content`       TEXT            NOT NULL                 COMMENT 'Long-term chat fact',
    `created_at`    DATETIME(3)     NOT NULL                 COMMENT 'Created at',
    `updated_at`    DATETIME(3)     NOT NULL                 COMMENT 'Updated at',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_semantic_memory_content` (`chat_type`, `target_id`, `content`(512)),
    KEY `idx_semantic_memory_chat_updated` (`chat_type`, `target_id`, `updated_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='Semantic memory table';

-- =============================================
-- 14. Cmd Usage Table
-- =============================================
CREATE TABLE IF NOT EXISTS `cmd_usage` (
    `id`            BIGINT          NOT NULL AUTO_INCREMENT  COMMENT 'Primary key',
    `time`          DATE            NOT NULL                 COMMENT 'Statistics date',
    `chat_type`     TINYINT         NOT NULL                 COMMENT 'Chat type: 0=group, 1=private',
    `target_id`     VARCHAR(64)     NOT NULL                 COMMENT 'Raw group id or user id',
    `user_id`       VARCHAR(64)     NOT NULL                 COMMENT 'Operator platform user id',
    `cmd`           VARCHAR(128)    NOT NULL                 COMMENT 'Command name',
    `count`         BIGINT          NOT NULL DEFAULT 1       COMMENT 'Usage count',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_cmd_usage_daily` (`time`, `chat_type`, `target_id`, `user_id`, `cmd`),
    KEY `idx_cmd_usage_user_id` (`user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='Daily command usage table';

-- =============================================
-- 15. AI Usage Table
-- =============================================
CREATE TABLE IF NOT EXISTS `ai_usage` (
    `id`             BIGINT          NOT NULL AUTO_INCREMENT  COMMENT 'Primary key',
    `time`           DATE            NOT NULL                 COMMENT 'Statistics date',
    `chat_type`      TINYINT         NOT NULL                 COMMENT 'Chat type: 0=group, 1=private',
    `target_id`      VARCHAR(64)     NOT NULL                 COMMENT 'Raw group id or user id',
    `user_id`        VARCHAR(64)     NOT NULL                 COMMENT 'Triggering platform user id, System for compaction',
    `source`         TINYINT         NOT NULL                 COMMENT 'Source: 0=group_chat, 1=group_auto_chat, 2=group_poke, 3=private_chat, 4=private_poke, 5=compact',
    `count`          BIGINT          NOT NULL DEFAULT 1       COMMENT 'Chat turns or compactions',
    `input_tokens`   BIGINT          NOT NULL DEFAULT 0       COMMENT 'Input token count',
    `output_tokens`  BIGINT          NOT NULL DEFAULT 0       COMMENT 'Output token count',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_ai_usage_daily` (`time`, `chat_type`, `target_id`, `user_id`, `source`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='Daily AI usage table';
