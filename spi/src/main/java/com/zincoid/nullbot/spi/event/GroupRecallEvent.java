package com.zincoid.nullbot.spi.event;

/**
 * 群聊消息撤回事件。
 * <p>Group chat message recall event.</p>
 *
 * @param selfId     the bot account id
 * @param groupId    the group id
 * @param userId     the id of the user who sent the recalled message
 * @param messageId  the id of the recalled message
 * @param operatorId the id of the user who recalled the message
 */
public record GroupRecallEvent(
        String selfId,
        String groupId,
        String userId,
        String messageId,
        String operatorId
) implements RecallEvent, GroupEvent {
}
