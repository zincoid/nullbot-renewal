package com.zincoid.nullbot.api.model;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

/**
 * 推理强度，持久化与序列化均为数字：0=MINIMAL 到 6=ULTRA。
 * <p>Reasoning effort persisted and serialized as a number: 0=MINIMAL through 6=ULTRA.</p>
 */
public enum Effort {

    MINIMAL(0, "minimal"),
    LOW(1, "low"),
    MEDIUM(2, "medium"),
    HIGH(3, "high"),
    XHIGH(4, "xhigh"),
    MAX(5, "max"),
    ULTRA(6, "ultra");

    private final Integer value;
    private final String label;

    Effort(Integer value, String label) {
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
    public static Effort fromValue(Integer value) {
        if (value == null) return null;
        for (Effort effort : values()) {
            if (effort.value.equals(value)) return effort;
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
    public static Effort fromLabel(String label) {
        if (label == null) return null;
        String normalized = label.trim();
        for (Effort effort : values()) {
            if (effort.label.equalsIgnoreCase(normalized)) return effort;
        }
        return null;
    }
}
