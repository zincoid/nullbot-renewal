package com.zincoid.nullbot.api.model;

import java.time.LocalDateTime;

/**
 * 宿主配置的原始记录，未应用默认值。
 * <p>Stored host configuration before applying defaults.</p>
 *
 * @param key         the configuration key
 * @param value       the stored value, or null when cleared
 * @param description the entry description
 * @param updatedAt   the time of the last update
 */
public record ConfigInfo(String key, String value, String description, LocalDateTime updatedAt) {

    // 配置值可能包含密钥，日志中只显示键名。
    @Override
    public String toString() {
        return "ConfigInfo[key=" + key + "]";
    }
}
