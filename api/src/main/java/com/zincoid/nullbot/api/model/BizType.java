package com.zincoid.nullbot.api.model;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

/**
 * 文件记录 {@code type} 承载的业务类型。
 * <p>Business type carried by a file record's {@code type}.</p>
 */
public enum BizType {

    IMAGE(0, "image"),
    VIDEO(1, "video"),
    AUDIO(2, "audio"),
    MEME(3, "meme");

    private final Integer value;
    private final String label;

    BizType(Integer value, String label) {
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
    public static BizType fromValue(Integer value) {
        if (value == null) return null;
        for (BizType type : values()) {
            if (type.value.equals(value)) return type;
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
    public static BizType fromLabel(String label) {
        if (label == null) return null;
        String normalized = label.trim();
        for (BizType type : values()) {
            if (type.label.equalsIgnoreCase(normalized)) return type;
        }
        return null;
    }
}
