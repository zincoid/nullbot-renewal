package com.zincoid.nullbot.core.module.identity;

import com.zincoid.nullbot.api.exception.BotException;
import com.zincoid.nullbot.core.platform.persistence.enums.ChatType;

/**
 * 在会话键与平台原始标识之间转换。
 * <p>Converts between chat keys and raw platform identifiers.</p>
 */
public final class ChatIds {

    private ChatIds() {
    }

    public static String of(ChatType type, String targetId) {
        return switch (type) {
            case GROUP -> ofGroup(targetId);
            case PRIVATE -> ofPrivate(targetId);
        };
    }

    /**
     * 构造群聊的会话标识。
     * <p>Builds the chat identifier of a group chat.</p>
     *
     * @param groupId the platform group id, which must not be blank
     * @return the composite chat id, e.g. {@code g:100}
     */
    public static String ofGroup(String groupId) {
        return "g:" + groupId;
    }

    /**
     * 构造私聊的会话标识。
     * <p>Builds the chat identifier of a private chat.</p>
     *
     * @param userId the platform user id, which must not be blank
     * @return the composite chat id, e.g. {@code p:2}
     */
    public static String ofPrivate(String userId) {
        return "p:" + userId;
    }

    /**
     * 解析会话标识的类型。
     * <p>Parses the type of a chat identifier.</p>
     *
     * @param chatId the composite chat id, or null
     * @return the chat type, or null when the identifier is unrecognized
     */
    public static ChatType type(String chatId) {
        if (chatId == null) return null;
        if (chatId.startsWith("g:")) return ChatType.GROUP;
        if (chatId.startsWith("p:")) return ChatType.PRIVATE;
        return null;
    }

    public static String requireTarget(String chatId) {
        String targetId = rawId(chatId);
        if (targetId == null || targetId.isBlank()) throw BotException.invalid("Unknown chat: " + chatId);
        IdentityValidation.requireId(targetId, "chatId");
        return targetId;
    }

    /**
     * 去掉会话标识的类型前缀。
     * <p>Strips the type prefix from a chat identifier.</p>
     *
     * @param chatId the composite chat id, or null
     * @return the raw platform id, or null when the identifier is unrecognized
     */
    public static String rawId(String chatId) {
        if (chatId == null) return null;
        if (chatId.startsWith("g:") || chatId.startsWith("p:")) return chatId.substring(2);
        return null;
    }
}
