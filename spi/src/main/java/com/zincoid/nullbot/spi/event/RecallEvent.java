package com.zincoid.nullbot.spi.event;

/**
 * 消息撤回事件（群聊 / 私聊）。
 * <p>Message recall event (group / private chat).</p>
 */
public sealed interface RecallEvent extends BotEvent permits
        GroupRecallEvent,
        PrivateRecallEvent {

    /**
     * 被撤回消息的发送者 ID。
     * <p>The id of the user who sent the recalled message.</p>
     *
     * @return the id of the user who sent the recalled message
     */
    String userId();

    /**
     * 被撤回的消息 ID。
     * <p>The id of the recalled message.</p>
     *
     * @return the id of the recalled message
     */
    String messageId();
}
