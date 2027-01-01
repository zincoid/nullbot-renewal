package com.zincoid.nullbot.core.module.config;

import com.zincoid.nullbot.api.exception.BotException;
import com.zincoid.nullbot.core.platform.persistence.po.Config;
import lombok.Getter;

/**
 * 全局配置的键名、默认值和校验规则。
 * <p>Keys, defaults and validation rules for global settings.</p>
 */
@Getter
public enum ConfigKey {

    CMD_PREFIX("cmd_prefix", "#", "Command prefix"),
    DEFAULT_LANGUAGE("default_language", "zh", "Default reply language (zh/en)"),
    MESSAGE_HISTORY_MAX_LENGTH("message_history_max_length", "64", "Chat history window length"),
    AI_PROVIDER_API_URL("ai_provider_api_url", "", "OpenAI-compatible API base URL"),
    AI_PROVIDER_API_KEY("ai_provider_api_key", "", "OpenAI-compatible API key", true),
    AI_PROVIDER_MODEL("ai_provider_model", "", "Model name"),
    AI_CHAT_MAX_TOKENS("ai_chat_max_tokens", "1024", "Max output tokens per AI chat request"),
    AI_CHAT_MAX_TOOL_CALLS("ai_chat_max_tool_calls", "5", "Max tool call rounds per AI chat request"),
    AI_COMPACT_OUTPUT_MAX_TOKENS("ai_compact_output_max_tokens", "2048", "Max output tokens for episodic compaction"),
    AI_COMPACT_INPUT_MAX_LENGTH("ai_compact_input_max_length", "4096",
            "Max new-message characters for one episodic compaction"),
    AI_DEFAULT_PROMPT("ai_default_prompt", "You are a helpful assistant.", "Default chat system prompt");

    private final String key;
    private final String defaultValue;
    private final String description;
    private final boolean secret;

    ConfigKey(String key, String defaultValue, String description) {
        this(key, defaultValue, description, false);
    }

    ConfigKey(String key, String defaultValue, String description, boolean secret) {
        this.key = key;
        this.defaultValue = defaultValue;
        this.description = description;
        this.secret = secret;
    }

    /**
     * 按配置键或枚举名查找，忽略大小写。
     * <p>Looks up a setting by key or enum name, ignoring case.</p>
     *
     * @param raw the configuration key or enum name
     * @return the matching setting, or null if unknown
     */
    public static ConfigKey find(String raw) {
        for (ConfigKey entry : values()) {
            if (entry.key.equalsIgnoreCase(raw) || entry.name().equalsIgnoreCase(raw)) return entry;
        }
        return null;
    }

    /**
     * 记录缺失或值为 null 时使用默认值，保留已存储的空字符串。
     * <p>Uses the default for absent or null values and preserves stored empty strings.</p>
     *
     * @param stored the stored row, if present
     * @return the effective setting value
     */
    public String valueOrDefault(Config stored) {
        return stored == null || stored.getValue() == null ? defaultValue : stored.getValue();
    }

    static ConfigKey require(String key) {
        if (key == null || key.isBlank()) throw BotException.invalid("Missing config key");
        ConfigKey entry = find(key);
        if (entry == null) throw BotException.notFound("Unknown config key: " + key);
        return entry;
    }

    String normalize(String value) {
        if (value == null) return null;
        switch (this) {
            case DEFAULT_LANGUAGE -> {
                return requireEnum(value, "zh", "en");
            }
            case AI_CHAT_MAX_TOOL_CALLS -> requireAtLeast(parseInt(value), 0);
            case MESSAGE_HISTORY_MAX_LENGTH, AI_CHAT_MAX_TOKENS,
                    AI_COMPACT_OUTPUT_MAX_TOKENS, AI_COMPACT_INPUT_MAX_LENGTH ->
                    requireAtLeast(parseInt(value), 1);
        }
        return value;
    }

    int parseInt(String value) {
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException e) {
            throw BotException.invalid(key + " must be an integer", e);
        }
    }

    private String requireEnum(String value, String... allowed) {
        String input = value.trim();
        for (String option : allowed) {
            if (option.equalsIgnoreCase(input)) return option;
        }
        throw BotException.invalid(key + " must be one of " + String.join(", ", allowed));
    }

    private void requireAtLeast(int value, int minimum) {
        if (value < minimum) throw BotException.invalid(key + " must be at least " + minimum);
    }
}
