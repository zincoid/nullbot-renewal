package com.zincoid.nullbot.spi.event;

/**
 * 戳一戳事件（群聊 / 私聊）。
 * <p>Poke event (group / private chat).</p>
 */
public sealed interface PokeEvent extends BotEvent permits
        GroupPokeEvent,
        PrivatePokeEvent {

    /**
     * 戳人者 ID。
     * <p>The id of the user who sent the poke.</p>
     *
     * @return the id of the user who sent the poke
     */
    String userId();

    /**
     * 被戳者 ID。
     * <p>The poked user's id.</p>
     *
     * @return the poked user's id
     */
    String targetId();
}
