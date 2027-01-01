package com.zincoid.nullbot.spi.event;

/**
 * 退群事件（主动退群或被踢）。
 * <p>Group leave event (left voluntarily or kicked).</p>
 *
 * @param selfId     the bot account id
 * @param groupId    the group id
 * @param userId     the leaving user's id
 * @param operatorId the operator id reported when the user left
 * @param kicked     whether the user was kicked
 */
public record GroupLeaveEvent(
        String selfId,
        String groupId,
        String userId,
        String operatorId,
        boolean kicked
) implements BotEvent, GroupEvent {
}
