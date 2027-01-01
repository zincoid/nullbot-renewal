package com.zincoid.nullbot.spi.event;

/**
 * 私聊戳一戳事件。
 * <p>Private chat poke event.</p>
 *
 * @param selfId   the bot account id
 * @param userId   the id of the user who sent the poke
 * @param targetId the poked user's id
 */
public record PrivatePokeEvent(
        String selfId,
        String userId,
        String targetId
) implements PokeEvent, PrivateEvent {
}
