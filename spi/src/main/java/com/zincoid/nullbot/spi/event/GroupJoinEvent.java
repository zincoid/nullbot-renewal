package com.zincoid.nullbot.spi.event;

/**
 * 入群事件。
 * <p>Group join event.</p>
 *
 * @param selfId     the bot account id
 * @param groupId    the group id
 * @param userId     the joining user's id
 * @param operatorId the operator id reported when the user joined
 */
public record GroupJoinEvent(
        String selfId,
        String groupId,
        String userId,
        String operatorId
) implements BotEvent, GroupEvent {
}
