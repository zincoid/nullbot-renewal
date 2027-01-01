package com.zincoid.nullbot.spi.event;

/**
 * 私聊消息撤回事件。
 * <p>Private chat message recall event.</p>
 *
 * @param selfId    the bot account id
 * @param userId    the id of the user who sent the recalled message
 * @param messageId the id of the recalled message
 */
public record PrivateRecallEvent(
        String selfId,
        String userId,
        String messageId
) implements RecallEvent, PrivateEvent {
}
