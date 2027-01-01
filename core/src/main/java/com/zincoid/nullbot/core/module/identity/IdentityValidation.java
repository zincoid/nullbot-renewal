package com.zincoid.nullbot.core.module.identity;

import com.zincoid.nullbot.api.exception.BotException;

/**
 * 校验平台 ID 与登记名称，保留原始值。
 * <p>Validates platform ids and registered names without normalizing them.</p>
 */
public final class IdentityValidation {

    private IdentityValidation() {
    }

    public static void requireId(String id, String field) {
        if (id == null || id.isBlank()) throw BotException.invalid("Missing key: " + field);
        checkIdLength(id, field);
    }

    static void requireRegistration(String id, String name) {
        if (id == null || id.isBlank()) throw BotException.invalid("Missing key: id");
        if (name == null || name.isBlank()) throw BotException.invalid("Missing key: name");
        checkLengths(id, name);
    }

    static void checkLengths(String id, String name) {
        checkIdLength(id, "id");
        if (name.length() > 256) throw BotException.invalid("name must not exceed 256 characters");
    }

    private static void checkIdLength(String id, String field) {
        if (id != null && id.length() > 64) throw BotException.invalid(field + " must not exceed 64 characters");
    }
}
