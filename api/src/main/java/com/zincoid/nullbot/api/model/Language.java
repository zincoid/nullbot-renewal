package com.zincoid.nullbot.api.model;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

/**
 * 回复语言，持久化与序列化均为数字：0=AUTO、1=ZH、2=EN。
 * <p>Reply language persisted and serialized as a number: 0=AUTO, 1=ZH, 2=EN.</p>
 */
public enum Language {

    AUTO(0, "auto"),
    ZH(1, "zh"),
    EN(2, "en");

    private final Integer value;
    private final String label;

    Language(Integer value, String label) {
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
    public static Language fromValue(Integer value) {
        if (value == null) return null;
        for (Language language : values()) {
            if (language.value.equals(value)) return language;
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
    public static Language fromLabel(String label) {
        if (label == null) return null;
        String normalized = label.trim();
        for (Language language : values()) {
            if (language.label.equalsIgnoreCase(normalized)) return language;
        }
        return null;
    }
}
