package com.zincoid.nullbot.api.model;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

/**
 * 限速维度：按用户、按群或按功能独立计数。
 * <p>Rate limit scope: counting per user, per group, or per function.</p>
 */
public enum LimitScope {

    USER(0, "user"),
    GROUP(1, "group"),
    FUNC(2, "func");

    private final Integer value;
    private final String label;

    LimitScope(Integer value, String label) {
        this.value = value;
        this.label = label;
    }

    @JsonValue
    public Integer getValue() {
        return value;
    }

    public String getLabel() {
        return label;
    }

    /**
     * 按持久化或 JSON 数值查找枚举项。
     * <p>Looks up a stored or serialized numeric value.</p>
     *
     * @param value the numeric code
     * @return the matching constant, or null for an unknown or missing code
     */
    @JsonCreator
    public static LimitScope fromValue(Integer value) {
        if (value == null) return null;
        for (LimitScope scope : values()) {
            if (scope.value.equals(value)) return scope;
        }
        return null;
    }

    /**
     * 忽略首尾空白和大小写匹配标签。
     * <p>Matches a trimmed label without regard to case.</p>
     *
     * @param label the display label
     * @return the matching constant, or null if there is no match
     */
    public static LimitScope fromLabel(String label) {
        if (label == null) return null;
        String normalized = label.trim();
        for (LimitScope scope : values()) {
            if (scope.label.equalsIgnoreCase(normalized)) return scope;
        }
        return null;
    }
}
