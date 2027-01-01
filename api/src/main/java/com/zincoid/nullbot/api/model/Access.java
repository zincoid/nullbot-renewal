package com.zincoid.nullbot.api.model;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

/**
 * 用户或群组的限权等级。
 * <p>Access level of a user or group.</p>
 */
public enum Access {

    BANNED(-2, "banned"),
    RESTRICTED(-1, "restricted"),
    NORMAL(0, "normal"),
    MANAGER(1, "manager"),
    ADMIN(2, "admin");

    private final Integer value;
    private final String label;

    Access(Integer value, String label) {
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
    public static Access fromValue(Integer value) {
        if (value == null) return null;
        for (Access access : values()) {
            if (access.value.equals(value)) return access;
        }
        return null;
    }
}
