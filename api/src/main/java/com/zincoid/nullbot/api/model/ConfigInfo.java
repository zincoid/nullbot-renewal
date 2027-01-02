package com.zincoid.nullbot.api.model;

import java.time.LocalDateTime;

/**
 * 宿主配置的原始记录，未应用默认值。
 * <p>Stored host configuration before applying defaults.
 *
 * @param key         the configuration key
 * @param value       the stored value, or null when cleared
 * @param description the entry description
 * @param updatedAt   the time of the last update
 */
public record ConfigInfo(String key, String value, String description, LocalDateTime updatedAt) {

    @Override
    public String toString() {
        // Log only the key because the value may contain secrets
        return "ConfigInfo[key=" + key + "]";
    }
}
