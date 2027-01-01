package com.zincoid.nullbot.spi.event;

/**
 * 群聊戳一戳事件。
 * <p>Group chat poke event.</p>
 *
 * @param selfId   the bot account id
 * @param groupId  the group id
 * @param userId   the id of the user who sent the poke
 * @param targetId the poked user's id
 */
public record GroupPokeEvent(
        String selfId,
        String groupId,
        String userId,
        String targetId
) implements PokeEvent, GroupEvent {
}
