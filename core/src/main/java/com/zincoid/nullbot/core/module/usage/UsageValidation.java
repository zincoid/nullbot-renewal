package com.zincoid.nullbot.core.module.usage;

import com.zincoid.nullbot.api.exception.BotException;
import com.zincoid.nullbot.core.module.identity.IdentityValidation;
import com.zincoid.nullbot.core.platform.persistence.enums.ChatType;

/**
 * 校验用量归属，保留平台标识的原始值。
 * <p>Validates usage attribution without normalizing platform identifiers.
 */
final class UsageValidation {

    private UsageValidation() {
    }

    static void checkCaller(ChatType chatType, String targetId, String userId) {
        checkTarget(chatType, targetId);
        IdentityValidation.checkId(userId, "userId");
        if (chatType == ChatType.PRIVATE && !targetId.equals(userId)) {
            throw BotException.invalid("Private chat targetId must match userId");
        }
    }

    static void checkTarget(ChatType chatType, String targetId) {
        if (chatType == null) throw BotException.invalid("Missing key: chatType");
        IdentityValidation.checkId(targetId, "targetId");
    }
}
