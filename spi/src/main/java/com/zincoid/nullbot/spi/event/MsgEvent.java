package com.zincoid.nullbot.spi.event;

import com.zincoid.nullbot.spi.model.MsgContent;

/**
 * 消息事件（群聊 / 私聊）。
 * <p>Message event (group / private chat).</p>
 */
public sealed interface MsgEvent extends BotEvent permits
        GroupMsgEvent,
        PrivateMsgEvent {

    /**
     * 发送者 ID。
     * <p>The sender's id.</p>
     *
     * @return the sender ID
     */
    String userId();

    /**
     * 消息 ID。
     * <p>The message id.</p>
     *
     * @return the message ID
     */
    String messageId();

    /**
     * 发送者昵称。
     * <p>The sender's nickname.</p>
     *
     * @return the sender display name
     */
    String nickname();

    /**
     * 消息内容。
     * <p>The message content.</p>
     *
     * @return the message segments
     */
    MsgContent content();

    /**
     * 是否 @ 了机器人。
     * <p>Whether the bot is mentioned.</p>
     *
     * @return true if the message mentions the bot
     */
    boolean at();
}
