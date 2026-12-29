package com.zincoid.nullbot.core.module.usage;

import com.zincoid.nullbot.api.exception.BotException;
import com.zincoid.nullbot.core.platform.persistence.enums.ChatType;

/**
 * 校验用量归属，保留平台标识的原始值。
 * <p>Validates usage attribution without normalizing platform identifiers.</p>
 */
final class UsageValidation {

    private UsageValidation() {
    }

    static void requireCaller(ChatType chatType, String targetId, String userId) {
        requireTarget(chatType, targetId);
        requireId(userId, "userId");
        if (chatType == ChatType.PRIVATE && !targetId.equals(userId)) {
            throw BotException.invalid("Private chat targetId must match userId");
        }
    }

    static void requireTarget(ChatType chatType, String targetId) {
        if (chatType == null) throw BotException.invalid("Missing key: chatType");
        requireId(targetId, "targetId");
    }

    static void requireId(String id, String field) {
        if (id == null || id.isBlank()) throw BotException.invalid("Missing key: " + field);
        if (id.length() > 64) throw BotException.invalid(field + " must not exceed 64 characters");
    }
}
