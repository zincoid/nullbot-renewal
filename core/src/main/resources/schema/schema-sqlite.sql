-- =============================================
-- NullBot Database Schema (SQLite)
-- Mirrors schema-mysql.sql. Applied automatically.
-- =============================================

-- 1. Config
CREATE TABLE IF NOT EXISTS `config` (
    `key`           VARCHAR(128)    NOT NULL PRIMARY KEY,
    `value`         TEXT            NULL,
    `updated_at`    DATETIME        NOT NULL
);

-- 2. User Identity
CREATE TABLE IF NOT EXISTS `user_identity` (
    `id`                      VARCHAR(64)  NOT NULL PRIMARY KEY,
    `name`                    VARCHAR(256) NOT NULL,
    `access`                  TINYINT      NOT NULL DEFAULT 0,
    `private_cmd_enabled`     BOOLEAN      NOT NULL DEFAULT 0,
    `private_ai_chat_enabled` BOOLEAN      NOT NULL DEFAULT 0
);

-- 3. User Setting
CREATE TABLE IF NOT EXISTS `user_setting` (
    `user_id`                            VARCHAR(64) NOT NULL PRIMARY KEY,
    `private_ai_prompt`                  TEXT        NULL,
    `private_ai_effort`                  TINYINT     NOT NULL DEFAULT 3,
    `private_ai_injection_guard_enabled` BOOLEAN     NOT NULL DEFAULT 1,
    `private_ai_episodic_memory_enabled` BOOLEAN     NOT NULL DEFAULT 0,
    `private_ai_semantic_memory_enabled` BOOLEAN     NOT NULL DEFAULT 0
);

-- 4. Group Identity
CREATE TABLE IF NOT EXISTS `group_identity` (
    `id`              VARCHAR(64)     NOT NULL PRIMARY KEY,
    `name`            VARCHAR(256)    NOT NULL,
    `access`          TINYINT         NOT NULL DEFAULT 0,
    `cmd_enabled`     BOOLEAN         NOT NULL DEFAULT 0,
    `ai_chat_enabled` BOOLEAN         NOT NULL DEFAULT 0
);

-- 5. Group Setting
CREATE TABLE IF NOT EXISTS `group_setting` (
    `group_id`                   VARCHAR(64) NOT NULL PRIMARY KEY,
    `language`                   TINYINT     NOT NULL DEFAULT 0,
    `join_notice_enabled`        BOOLEAN     NOT NULL DEFAULT 0,
    `leave_notice_enabled`       BOOLEAN     NOT NULL DEFAULT 0,
    `anti_recall_enabled`        BOOLEAN     NOT NULL DEFAULT 0,
    `limit_enabled`              BOOLEAN     NOT NULL DEFAULT 1,
    `limit_scope`                TINYINT     NOT NULL DEFAULT 0,
    `limit_capacity`             INT         NOT NULL DEFAULT 5,
    `limit_refill`               INT         NOT NULL DEFAULT 2,
    `limit_interval`             INT         NOT NULL DEFAULT 1,
    `ai_prompt`                  TEXT        NULL,
    `ai_effort`                  TINYINT     NOT NULL DEFAULT 3,
    `ai_injection_guard_enabled` BOOLEAN     NOT NULL DEFAULT 1,
    `ai_episodic_memory_enabled` BOOLEAN     NOT NULL DEFAULT 0,
    `ai_semantic_memory_enabled` BOOLEAN     NOT NULL DEFAULT 0,
    `ai_auto_chat_enabled`       BOOLEAN     NOT NULL DEFAULT 0,
    `ai_auto_chat_frequency`     DOUBLE      NOT NULL DEFAULT 0.001
);

-- 6. Group Keyword
CREATE TABLE IF NOT EXISTS `group_keyword` (
    `id`            INTEGER         NOT NULL PRIMARY KEY AUTOINCREMENT,
    `group_id`      VARCHAR(64)     NOT NULL,
    `keyword`       VARCHAR(128)    NOT NULL,
    `cmd`           VARCHAR(128)    NOT NULL,
    `args`          TEXT            NOT NULL,              -- JSON array, [] when empty
    `enabled`       BOOLEAN         NOT NULL DEFAULT 1
);
CREATE UNIQUE INDEX IF NOT EXISTS `uk_group_keyword_match` ON `group_keyword` (`group_id`, `keyword`);

-- 7. Command Disable
CREATE TABLE IF NOT EXISTS `cmd_disable` (
    `id`            INTEGER         NOT NULL PRIMARY KEY AUTOINCREMENT,
    `chat_type`     TINYINT         NOT NULL,              -- 0 = group, 1 = private
    `target_id`     VARCHAR(64)     NOT NULL,              -- group id or private user id
    `user_id`       VARCHAR(64)     NOT NULL,              -- target user, '*' for the whole group
    `cmd`           VARCHAR(128)    NOT NULL,
    `expires_at`    DATETIME        NULL                   -- NULL means permanent
);
CREATE UNIQUE INDEX IF NOT EXISTS `uk_cmd_disable_scope`
    ON `cmd_disable` (`chat_type`, `target_id`, `cmd`, `user_id`);

-- 8. File
CREATE TABLE IF NOT EXISTS `file` (
    `id`            INTEGER         NOT NULL PRIMARY KEY AUTOINCREMENT,
    `user_id`       VARCHAR(64)     NULL,                  -- platform user id, NULL for console uploads
    `original`      VARCHAR(256)    NOT NULL,              -- editable display name
    `stored`        VARCHAR(256)    NOT NULL,              -- host-generated filename on disk
    `description`   VARCHAR(256)    NULL,
    `size`          BIGINT          NOT NULL,              -- file size in bytes
    `type`          TINYINT         NOT NULL,              -- 0=IMAGE, 1=VIDEO, 2=AUDIO, 3=MEME
    `created_at`    DATETIME        NOT NULL
);
CREATE INDEX IF NOT EXISTS `idx_file_type` ON `file` (`type`);

-- 9. Message
CREATE TABLE IF NOT EXISTS `message` (
    `id`            INTEGER         NOT NULL PRIMARY KEY AUTOINCREMENT,
    `chat_type`     TINYINT         NOT NULL,              -- 0 = group, 1 = private
    `target_id`     VARCHAR(64)     NOT NULL,
    `external_id`   VARCHAR(64)     NOT NULL,
    `sender_id`     VARCHAR(64)     NOT NULL,
    `sender_name`   VARCHAR(256)    NOT NULL,
    `role`          TINYINT         NOT NULL,              -- 0=USER, 1=ASSISTANT
    `status`        TINYINT         NOT NULL DEFAULT 0,    -- 0=UNREAD, 1=READ, 2=COMPACTED
    `content`       TEXT            NOT NULL,
    `reasoning`     TEXT            NULL,
    `created_at`    DATETIME        NOT NULL
);
CREATE UNIQUE INDEX IF NOT EXISTS `uk_message_chat_external`
    ON `message` (`chat_type`, `target_id`, `external_id`);
CREATE INDEX IF NOT EXISTS `idx_message_chat_created`
    ON `message` (`chat_type`, `target_id`, `created_at`);

-- 10. Attachment
CREATE TABLE IF NOT EXISTS `attachment` (
    `id`            INTEGER         NOT NULL PRIMARY KEY AUTOINCREMENT,
    `message_id`    INTEGER         NOT NULL,
    `original`      VARCHAR(256)    NOT NULL,
    `stored`        VARCHAR(256)    NOT NULL,
    `size`          BIGINT          NOT NULL,
    `created_at`    DATETIME        NOT NULL,
    CONSTRAINT `fk_attachment_message` FOREIGN KEY (`message_id`) REFERENCES `message` (`id`) ON DELETE RESTRICT
);
CREATE INDEX IF NOT EXISTS `idx_attachment_message_id` ON `attachment` (`message_id`);

-- 11. Quote
CREATE TABLE IF NOT EXISTS `quote` (
    `id`            INTEGER         NOT NULL PRIMARY KEY AUTOINCREMENT,
    `author_id`     VARCHAR(64)     NOT NULL,              -- author platform user id
    `author_name`   VARCHAR(256)    NOT NULL,              -- author name at collection time
    `text`          TEXT            NOT NULL,
    `created_at`    DATETIME        NOT NULL               -- collection time
);
CREATE INDEX IF NOT EXISTS `idx_quote_author_id` ON `quote` (`author_id`);
CREATE INDEX IF NOT EXISTS `idx_quote_created_at` ON `quote` (`created_at`);

-- 12. Episodic Memory
CREATE TABLE IF NOT EXISTS `episodic_memory` (
    `id`            INTEGER         NOT NULL PRIMARY KEY AUTOINCREMENT,
    `chat_type`     TINYINT         NOT NULL,              -- 0 = group, 1 = private
    `target_id`     VARCHAR(64)     NOT NULL,
    `content`       TEXT            NOT NULL,
    `created_at`    DATETIME        NOT NULL,
    `updated_at`    DATETIME        NOT NULL
);
CREATE UNIQUE INDEX IF NOT EXISTS `uk_episodic_memory_chat`
    ON `episodic_memory` (`chat_type`, `target_id`);

-- 13. Semantic Memory
CREATE TABLE IF NOT EXISTS `semantic_memory` (
    `id`            INTEGER         NOT NULL PRIMARY KEY AUTOINCREMENT,
    `chat_type`     TINYINT         NOT NULL,              -- 0 = group, 1 = private
    `target_id`     VARCHAR(64)     NOT NULL,
    `content`       TEXT            NOT NULL,
    `created_at`    DATETIME        NOT NULL,
    `updated_at`    DATETIME        NOT NULL
);
CREATE UNIQUE INDEX IF NOT EXISTS `uk_semantic_memory_content`
    ON `semantic_memory` (`chat_type`, `target_id`, `content`);
CREATE INDEX IF NOT EXISTS `idx_semantic_memory_chat_updated`
    ON `semantic_memory` (`chat_type`, `target_id`, `updated_at`);

-- 14. Cmd Usage
CREATE TABLE IF NOT EXISTS `cmd_usage` (
    `id`            INTEGER         NOT NULL PRIMARY KEY,
    `time`          DATE            NOT NULL,              -- statistics date
    `chat_type`     TINYINT         NOT NULL,              -- 0 = group, 1 = private
    `target_id`     VARCHAR(64)     NOT NULL,              -- raw group id or user id
    `user_id`       VARCHAR(64)     NOT NULL,              -- operator user id
    `cmd`           VARCHAR(128)    NOT NULL,              -- command name
    `count`         BIGINT          NOT NULL DEFAULT 1     -- usage count
);
CREATE UNIQUE INDEX IF NOT EXISTS `uk_cmd_usage_daily`
    ON `cmd_usage` (`time`, `chat_type`, `target_id`, `user_id`, `cmd`);
CREATE INDEX IF NOT EXISTS `idx_cmd_usage_user_id` ON `cmd_usage` (`user_id`);

-- 15. AI Usage
CREATE TABLE IF NOT EXISTS `ai_usage` (
    `id`             INTEGER         NOT NULL PRIMARY KEY,
    `time`           DATE            NOT NULL,              -- statistics date
    `chat_type`      TINYINT         NOT NULL,              -- 0 = group, 1 = private
    `target_id`      VARCHAR(64)     NOT NULL,              -- raw group id or user id
    `user_id`        VARCHAR(64)     NOT NULL,              -- triggering user id, System for compaction
    `source`         TINYINT         NOT NULL,              -- 0=group_chat, 1=group_auto_chat, 2=group_poke, 3=private_chat, 4=private_poke, 5=compact
    `count`          BIGINT          NOT NULL DEFAULT 1,    -- chat turns or compactions
    `input_tokens`   BIGINT          NOT NULL DEFAULT 0,
    `output_tokens`  BIGINT          NOT NULL DEFAULT 0
);
CREATE UNIQUE INDEX IF NOT EXISTS `uk_ai_usage_daily`
    ON `ai_usage` (`time`, `chat_type`, `target_id`, `user_id`, `source`);
