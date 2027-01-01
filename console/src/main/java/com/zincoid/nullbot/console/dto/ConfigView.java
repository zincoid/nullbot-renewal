package com.zincoid.nullbot.console.dto;

import com.zincoid.nullbot.core.module.config.ConfigKey;
import com.zincoid.nullbot.core.platform.persistence.po.Config;

import java.time.LocalDateTime;
import java.util.Objects;

/**
 * 展示配置的有效值、默认值及是否包含敏感信息。
 * <p>Exposes the effective value, default and sensitivity of a setting.</p>
 *
 * @param key          the configuration key
 * @param value        the effective value
 * @param defaultValue the default value
 * @param description  the description
 * @param secret       whether the entry is marked as secret
 * @param customized   whether the effective value differs from the default
 * @param updatedAt    the last update time, nullable when not stored
 */
public record ConfigView(
        String key,
        String value,
        String defaultValue,
        String description,
        boolean secret,
        boolean customized,
        LocalDateTime updatedAt
) {

    /**
     * 由配置字典与存储记录构建视图。
     * <p>Builds the view from the config dictionary and the stored entry.</p>
     *
     * @param configKey the config dictionary entry
     * @param config    the stored entry, nullable
     * @return the view
     */
    public static ConfigView of(ConfigKey configKey, Config config) {
        String value = configKey.valueOrDefault(config);
        return new ConfigView(
                configKey.getKey(),
                value,
                configKey.getDefaultValue(),
                configKey.getDescription(),
                configKey.isSecret(),
                !Objects.equals(value, configKey.getDefaultValue()),
                config == null ? null : config.getUpdatedAt());
    }
}
