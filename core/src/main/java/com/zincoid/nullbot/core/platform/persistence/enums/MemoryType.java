package com.zincoid.nullbot.core.platform.persistence.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import lombok.Getter;

/**
 * 记忆记录 {@code type} 承载的类型。
 * <p>Type carried by a memory record's {@code type}.</p>
 */
@Getter
public enum MemoryType {

    EPISODIC(0, "episodic"),
    SEMANTIC(1, "semantic");

    @EnumValue
    private final Integer value;
    private final String label;

    MemoryType(Integer value, String label) {
        this.value = value;
        this.label = label;
    }

    @JsonValue
    public Integer getValue() {
        return value;
    }

    /**
     * 按持久化数值查找记忆类型。
     * <p>Resolves the memory type from its persisted value.</p>
     *
     * @param value stored numeric code
     * @return the matching constant, or null for a missing or unknown code
     */
    @JsonCreator
    public static MemoryType fromValue(Integer value) {
        if (value == null) return null;
        for (MemoryType type : values()) {
            if (type.value.equals(value)) return type;
        }
        return null;
    }
}
