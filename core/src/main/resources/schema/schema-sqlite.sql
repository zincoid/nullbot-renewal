-- NullBot SQLite 表结构，启动时自动执行。
-- 与仓库根目录的 schema-mysql.sql 保持一致。

-- 全局配置
CREATE TABLE IF NOT EXISTS `config` (
    `id`            INTEGER         PRIMARY KEY AUTOINCREMENT,
    `key`           VARCHAR(100)    NOT NULL,
    `value`         TEXT            DEFAULT NULL,
    `description`   VARCHAR(255)    DEFAULT NULL,
    `updated_at`    DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE UNIQUE INDEX IF NOT EXISTS `uk_config_key` ON `config` (`key`);

-- 用户
CREATE TABLE IF NOT EXISTS `user` (
    `id`                      VARCHAR(64)  NOT NULL PRIMARY KEY,
    `name`                    VARCHAR(255) NOT NULL,
    `access`                  TINYINT      NOT NULL DEFAULT 0,
    `private_cmd_enabled`     BOOLEAN      NOT NULL DEFAULT 0,
    `private_ai_chat_enabled` BOOLEAN      NOT NULL DEFAULT 0
);

-- 用户设置
CREATE TABLE IF NOT EXISTS `user_setting` (
    `id`                         INTEGER     PRIMARY KEY AUTOINCREMENT,
    `user_id`                    VARCHAR(64) NOT NULL,
    `private_ai_prompt`          TEXT        DEFAULT NULL,
    `private_ai_effort`          TINYINT     NOT NULL DEFAULT 3,
    `private_ai_injection_guard_enabled` BOOLEAN NOT NULL DEFAULT 1,
    `private_ai_episodic_memory_enabled` BOOLEAN NOT NULL DEFAULT 0,
    `private_ai_semantic_memory_enabled` BOOLEAN NOT NULL DEFAULT 0
);
CREATE UNIQUE INDEX IF NOT EXISTS `uk_user_setting_user_id` ON `user_setting` (`user_id`);

-- 群组
CREATE TABLE IF NOT EXISTS `group` (
    `id`              VARCHAR(64)     NOT NULL PRIMARY KEY,
    `name`            VARCHAR(255)    NOT NULL,
    `access`          TINYINT         NOT NULL DEFAULT 0,
    `cmd_enabled`     BOOLEAN         NOT NULL DEFAULT 1,
    `ai_chat_enabled` BOOLEAN         NOT NULL DEFAULT 1
);

-- 群组设置
CREATE TABLE IF NOT EXISTS `group_setting` (
    `id`                   INTEGER     PRIMARY KEY AUTOINCREMENT,
    `group_id`             VARCHAR(64) NOT NULL,
    `language`             TINYINT     NOT NULL DEFAULT 0,
    `join_notice_enabled`  BOOLEAN     NOT NULL DEFAULT 0,
    `leave_notice_enabled` BOOLEAN     NOT NULL DEFAULT 0,
    `anti_recall_enabled`  BOOLEAN     NOT NULL DEFAULT 0,
    `limit_enabled`        BOOLEAN     NOT NULL DEFAULT 1,
    `limit_scope`          TINYINT     NOT NULL DEFAULT 0,
    `limit_capacity`       INT         NOT NULL DEFAULT 5,
    `limit_refill`         INT         NOT NULL DEFAULT 2,
    `limit_interval`       INT         NOT NULL DEFAULT 1,
    `ai_prompt`            TEXT        DEFAULT NULL,
    `ai_effort`            TINYINT     NOT NULL DEFAULT 3,
    `ai_auto_chat_enabled` BOOLEAN     NOT NULL DEFAULT 0,
    `ai_chat_frequency`    DOUBLE      NOT NULL DEFAULT 0.001,
    `ai_injection_guard_enabled` BOOLEAN NOT NULL DEFAULT 1,
    `ai_episodic_memory_enabled` BOOLEAN NOT NULL DEFAULT 0,
    `ai_semantic_memory_enabled` BOOLEAN NOT NULL DEFAULT 0
);
CREATE UNIQUE INDEX IF NOT EXISTS `uk_group_setting_group_id` ON `group_setting` (`group_id`);

-- 群关键词
CREATE TABLE IF NOT EXISTS `group_keyword` (
    `id`            INTEGER         PRIMARY KEY AUTOINCREMENT,
    `group_id`      VARCHAR(64)     NOT NULL,
    `keyword`       VARCHAR(255)    NOT NULL,
    `cmd`           VARCHAR(128)    NOT NULL,
    `args`          TEXT            DEFAULT NULL,
    `enabled`       BOOLEAN         NOT NULL DEFAULT 1
);
CREATE UNIQUE INDEX IF NOT EXISTS `uk_group_keyword` ON `group_keyword` (`group_id`, `keyword`);

-- 指令禁用规则
CREATE TABLE IF NOT EXISTS `cmd_disable` (
    `id`            INTEGER         PRIMARY KEY AUTOINCREMENT,
    `chat_type`     TINYINT         NOT NULL,              -- 0 为群聊，1 为私聊
    `chat_id`       VARCHAR(64)     NOT NULL,              -- 群号或私聊用户 ID
    `user_id`       VARCHAR(64)     NOT NULL,              -- 目标用户 ID，'*' 表示全群
    `cmd`           VARCHAR(128)    NOT NULL,
    `expires_at`    DATETIME        DEFAULT NULL           -- NULL 表示永久生效
);
CREATE UNIQUE INDEX IF NOT EXISTS `uk_cmd_disable`
    ON `cmd_disable` (`chat_type`, `chat_id`, `cmd`, `user_id`);

-- 文件
CREATE TABLE IF NOT EXISTS `file` (
    `id`            INTEGER         PRIMARY KEY AUTOINCREMENT,
    `user_id`       VARCHAR(64)     NOT NULL,
    `original`      VARCHAR(255)    NOT NULL,
    `stored`        VARCHAR(255)    NOT NULL,
    `description`   VARCHAR(255)    DEFAULT NULL,
    `size`          BIGINT          NOT NULL DEFAULT 0,
    `type`          TINYINT         NOT NULL DEFAULT 0,
    `created_at`    DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX IF NOT EXISTS `idx_file_user_id` ON `file` (`user_id`);
CREATE INDEX IF NOT EXISTS `idx_file_type` ON `file` (`type`);
CREATE INDEX IF NOT EXISTS `idx_file_created_at` ON `file` (`created_at`);

-- 消息
CREATE TABLE IF NOT EXISTS `message` (
    `id`            VARCHAR(64)     NOT NULL PRIMARY KEY,
    `chat_id`       VARCHAR(64)     NOT NULL,
    `user_id`       VARCHAR(64)     NOT NULL,
    `role`          TINYINT         NOT NULL DEFAULT 0,
    `status`        TINYINT         NOT NULL DEFAULT 0,    -- 0 为未读，1 为已读，2 为已压缩
    `nickname`      VARCHAR(255)    NOT NULL,
    `content`       TEXT            DEFAULT NULL,
    `reasoning`     TEXT            DEFAULT NULL,
    `created_at`    DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX IF NOT EXISTS `idx_message_chat_created` ON `message` (`chat_id`, `created_at`);
CREATE INDEX IF NOT EXISTS `idx_message_created_at` ON `message` (`created_at`);

-- 记忆
CREATE TABLE IF NOT EXISTS `memory` (
    `id`            INTEGER     PRIMARY KEY AUTOINCREMENT,
    `chat_id`       VARCHAR(64) NOT NULL,
    `type`          TINYINT     NOT NULL,              -- 0 为情景记忆，1 为语义记忆
    `content`       TEXT        NOT NULL,
    `created_at`    DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    `updated_at`    DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX IF NOT EXISTS `idx_memory_chat_type` ON `memory` (`chat_id`, `type`);

-- 附件
CREATE TABLE IF NOT EXISTS `attachment` (
    `id`            INTEGER         PRIMARY KEY AUTOINCREMENT,
    `message_id`    VARCHAR(64)     DEFAULT NULL,
    `user_id`       VARCHAR(64)     NOT NULL,
    `original`      VARCHAR(255)    NOT NULL,
    `stored`        VARCHAR(255)    NOT NULL,
    `size`          BIGINT          NOT NULL DEFAULT 0,
    `created_at`    DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX IF NOT EXISTS `idx_attachment_message_id` ON `attachment` (`message_id`);

-- 语录
CREATE TABLE IF NOT EXISTS `quote` (
    `id`            INTEGER         PRIMARY KEY AUTOINCREMENT,
    `time`          DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP,
    `user_id`       VARCHAR(64)     NOT NULL,
    `nickname`      VARCHAR(255)    NOT NULL,
    `text`          VARCHAR(1000)   NOT NULL
);
CREATE INDEX IF NOT EXISTS `idx_quote_user_id` ON `quote` (`user_id`);
CREATE INDEX IF NOT EXISTS `idx_quote_time` ON `quote` (`time`);

-- 指令用量
CREATE TABLE IF NOT EXISTS `cmd_usage` (
    `id`            INTEGER         NOT NULL PRIMARY KEY,
    `time`          DATE            NOT NULL,
    `chat_type`     TINYINT         NOT NULL,              -- 0 为群聊，1 为私聊
    `target_id`     VARCHAR(64)     NOT NULL,              -- 原始群号或用户 ID
    `user_id`       VARCHAR(64)     NOT NULL,              -- 操作用户 ID
    `cmd`           VARCHAR(128)    NOT NULL,
    `count`         BIGINT          NOT NULL DEFAULT 1
);
CREATE UNIQUE INDEX IF NOT EXISTS `uk_cmd_usage_key`
    ON `cmd_usage` (`time`, `chat_type`, `target_id`, `user_id`, `cmd`);
CREATE INDEX IF NOT EXISTS `idx_cmd_usage_user_id` ON `cmd_usage` (`user_id`);

-- AI 用量
CREATE TABLE IF NOT EXISTS `ai_usage` (
    `id`             INTEGER         NOT NULL PRIMARY KEY,
    `time`           DATE            NOT NULL,
    `chat_type`      TINYINT         NOT NULL,              -- 0 为群聊，1 为私聊
    `target_id`      VARCHAR(64)     NOT NULL,              -- 原始群号或用户 ID
    `user_id`        VARCHAR(64)     NOT NULL,              -- 触发用户 ID
    `source`         TINYINT         NOT NULL,              -- AI 调用来源，对应 AiSource 的持久化数值
    `count`          BIGINT          NOT NULL DEFAULT 1,
    `input_tokens`   BIGINT          NOT NULL DEFAULT 0,
    `output_tokens`  BIGINT          NOT NULL DEFAULT 0
);
CREATE UNIQUE INDEX IF NOT EXISTS `uk_ai_usage_key`
    ON `ai_usage` (`time`, `chat_type`, `target_id`, `user_id`, `source`);
