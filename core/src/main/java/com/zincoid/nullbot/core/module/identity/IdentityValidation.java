package com.zincoid.nullbot.core.module.identity;

import com.zincoid.nullbot.api.exception.BotException;

/**
 * 校验用户和群的登记信息，保留平台提供的原始 ID 和名称。
 * <p>Validates registrations without changing platform IDs or names.</p>
 */
final class IdentityValidation {

    private IdentityValidation() {
    }

    static void requireRegistration(String id, String name) {
        if (id == null || id.isBlank()) throw BotException.invalid("Missing key: id");
        if (name == null || name.isBlank()) throw BotException.invalid("Missing key: name");
        checkLengths(id, name);
    }

    static void checkLengths(String id, String name) {
        if (id != null && id.length() > 64) throw BotException.invalid("id must not exceed 64 characters");
        if (name.length() > 256) throw BotException.invalid("name must not exceed 256 characters");
    }
}
