-- NullBot SQLite 表结构，启动时自动执行。
-- 与仓库根目录的 schema-mysql.sql 保持一致。

-- 全局配置
CREATE TABLE IF NOT EXISTS `config` (
    `key`           VARCHAR(128)    NOT NULL PRIMARY KEY,
    `value`         TEXT            NULL,
    `updated_at`    DATETIME        NOT NULL
);

-- 用户登记
CREATE TABLE IF NOT EXISTS `user_identity` (
    `id`                      VARCHAR(64)  NOT NULL PRIMARY KEY,
    `name`                    VARCHAR(256) NOT NULL,
    `access`                  TINYINT      NOT NULL DEFAULT 0,
    `private_cmd_enabled`     BOOLEAN      NOT NULL DEFAULT 0,
    `private_ai_chat_enabled` BOOLEAN      NOT NULL DEFAULT 0
);

-- 用户设置
CREATE TABLE IF NOT EXISTS `user_setting` (
    `user_id`                            VARCHAR(64) NOT NULL PRIMARY KEY,
    `private_ai_prompt`                  TEXT        NULL,
    `private_ai_effort`                  TINYINT     NOT NULL DEFAULT 3,
    `private_ai_injection_guard_enabled` BOOLEAN     NOT NULL DEFAULT 1,
    `private_ai_episodic_memory_enabled` BOOLEAN     NOT NULL DEFAULT 0,
    `private_ai_semantic_memory_enabled` BOOLEAN     NOT NULL DEFAULT 0
);

-- 群组登记
CREATE TABLE IF NOT EXISTS `group_identity` (
    `id`              VARCHAR(64)     NOT NULL PRIMARY KEY,
    `name`            VARCHAR(256)    NOT NULL,
    `access`          TINYINT         NOT NULL DEFAULT 0,
    `cmd_enabled`     BOOLEAN         NOT NULL DEFAULT 0,
    `ai_chat_enabled` BOOLEAN         NOT NULL DEFAULT 0
);

-- 群组设置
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

-- 群关键词
CREATE TABLE IF NOT EXISTS `group_keyword` (
    `id`            INTEGER         NOT NULL PRIMARY KEY AUTOINCREMENT,
    `group_id`      VARCHAR(64)     NOT NULL,
    `keyword`       VARCHAR(128)    NOT NULL,
    `cmd`           VARCHAR(128)    NOT NULL,
    `args`          TEXT            NOT NULL,
    `enabled`       BOOLEAN         NOT NULL DEFAULT 1
);
CREATE UNIQUE INDEX IF NOT EXISTS `uk_group_keyword` ON `group_keyword` (`group_id`, `keyword`);

-- 指令禁用规则
CREATE TABLE IF NOT EXISTS `cmd_disable` (
    `id`            INTEGER         NOT NULL PRIMARY KEY AUTOINCREMENT,
    `chat_type`     TINYINT         NOT NULL,              -- 0 为群聊，1 为私聊
    `target_id`     VARCHAR(64)     NOT NULL,              -- 群号或私聊用户 ID
    `user_id`       VARCHAR(64)     NOT NULL,              -- 目标用户 ID，'*' 表示全群
    `cmd`           VARCHAR(128)    NOT NULL,
    `expires_at`    DATETIME        NULL                   -- NULL 表示永久生效
);
CREATE UNIQUE INDEX IF NOT EXISTS `uk_cmd_disable`
    ON `cmd_disable` (`chat_type`, `target_id`, `cmd`, `user_id`);

-- 收藏文件
CREATE TABLE IF NOT EXISTS `file` (
    `id`            INTEGER         NOT NULL PRIMARY KEY AUTOINCREMENT,
    `user_id`       VARCHAR(64)     NULL,                  -- 平台用户 ID，控制台上传时为空
    `original`      VARCHAR(256)    NOT NULL,              -- 可编辑的展示名
    `stored`        VARCHAR(256)    NOT NULL,              -- 宿主生成的磁盘名
    `description`   VARCHAR(256)    NULL,
    `size`          BIGINT          NOT NULL,              -- 文件字节数
    `type`          TINYINT         NOT NULL,              -- 0 图片，1 视频，2 音频，3 表情包
    `created_at`    DATETIME        NOT NULL
);
CREATE INDEX IF NOT EXISTS `idx_file_user_id` ON `file` (`user_id`);
CREATE INDEX IF NOT EXISTS `idx_file_type` ON `file` (`type`);
CREATE INDEX IF NOT EXISTS `idx_file_created_at` ON `file` (`created_at`);

-- 消息
CREATE TABLE IF NOT EXISTS `message` (
    `id`            INTEGER         NOT NULL PRIMARY KEY AUTOINCREMENT,
    `chat_type`     TINYINT         NOT NULL,              -- 0 为群聊，1 为私聊
    `target_id`     VARCHAR(64)     NOT NULL,
    `external_id`   VARCHAR(64)     NOT NULL,
    `sender_id`     VARCHAR(64)     NOT NULL,
    `sender_name`   VARCHAR(256)    NOT NULL,
    `role`          TINYINT         NOT NULL,              -- 0 为用户，1 为助手
    `status`        TINYINT         NOT NULL DEFAULT 0,    -- 0 为未读，1 为已读，2 为已压缩
    `content`       TEXT            NOT NULL,
    `reasoning`     TEXT            NULL,
    `created_at`    DATETIME        NOT NULL
);
CREATE UNIQUE INDEX IF NOT EXISTS `uk_message_chat_external`
    ON `message` (`chat_type`, `target_id`, `external_id`);
CREATE INDEX IF NOT EXISTS `idx_message_chat_created`
    ON `message` (`chat_type`, `target_id`, `created_at`, `id`);
CREATE INDEX IF NOT EXISTS `idx_message_created_at` ON `message` (`created_at`);

-- 附件
CREATE TABLE IF NOT EXISTS `attachment` (
    `id`            INTEGER         NOT NULL PRIMARY KEY AUTOINCREMENT,
    `message_id`    INTEGER         NOT NULL,
    `original`      VARCHAR(256)    NOT NULL,
    `stored`        VARCHAR(256)    NOT NULL,
    `size`          BIGINT          NOT NULL,
    `created_at`    DATETIME        NOT NULL,
    FOREIGN KEY (`message_id`) REFERENCES `message` (`id`) ON DELETE RESTRICT
);
CREATE INDEX IF NOT EXISTS `idx_attachment_message_id` ON `attachment` (`message_id`);

-- 语录
CREATE TABLE IF NOT EXISTS `quote` (
    `id`            INTEGER         NOT NULL PRIMARY KEY AUTOINCREMENT,
    `author_id`     VARCHAR(64)     NOT NULL,              -- 原发言人的平台 ID
    `author_name`   VARCHAR(256)    NOT NULL,              -- 收录时的署名
    `text`          TEXT            NOT NULL,
    `created_at`    DATETIME        NOT NULL               -- 收录时间
);
CREATE INDEX IF NOT EXISTS `idx_quote_author_id` ON `quote` (`author_id`);
CREATE INDEX IF NOT EXISTS `idx_quote_created_at` ON `quote` (`created_at`);

-- 情景记忆
CREATE TABLE IF NOT EXISTS `episodic_memory` (
    `id`            INTEGER         NOT NULL PRIMARY KEY AUTOINCREMENT,
    `chat_type`     TINYINT         NOT NULL,              -- 0 为群聊，1 为私聊
    `target_id`     VARCHAR(64)     NOT NULL,
    `content`       TEXT            NOT NULL,
    `created_at`    DATETIME        NOT NULL,
    `updated_at`    DATETIME        NOT NULL
);
CREATE UNIQUE INDEX IF NOT EXISTS `uk_episodic_memory_chat`
    ON `episodic_memory` (`chat_type`, `target_id`);

-- 语义记忆
CREATE TABLE IF NOT EXISTS `semantic_memory` (
    `id`            INTEGER         NOT NULL PRIMARY KEY AUTOINCREMENT,
    `chat_type`     TINYINT         NOT NULL,              -- 0 为群聊，1 为私聊
    `target_id`     VARCHAR(64)     NOT NULL,
    `content`       TEXT            NOT NULL,
    `created_at`    DATETIME        NOT NULL,
    `updated_at`    DATETIME        NOT NULL
);
CREATE UNIQUE INDEX IF NOT EXISTS `uk_semantic_memory_content`
    ON `semantic_memory` (`chat_type`, `target_id`, `content`);
CREATE INDEX IF NOT EXISTS `idx_semantic_memory_chat_updated`
    ON `semantic_memory` (`chat_type`, `target_id`, `updated_at`, `id`);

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
