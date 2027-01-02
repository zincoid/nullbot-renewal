package com.zincoid.nullbot.core.bot.aichat;

import com.zincoid.nullbot.core.bot.account.BotSessionHolder;
import com.zincoid.nullbot.core.module.identity.ChatIds;
import com.zincoid.nullbot.core.platform.persistence.enums.AiSource;
import com.zincoid.nullbot.core.platform.persistence.enums.ChatType;
import com.zincoid.nullbot.spi.event.BotEvent;
import com.zincoid.nullbot.spi.event.GroupEvent;
import com.zincoid.nullbot.spi.port.BotClient;

/**
 * 关联本轮对话的账号、会话、事件与触发来源。
 * <p>Identifies the bot session, chat, event and trigger for one conversation turn.
 *
 * @param session  the account and outbound port
 * @param chatType the chat type
 * @param targetId the platform id of the group or user
 * @param chatId   the composite chat id
 * @param event    the triggering event
 * @param source   the trigger source
 */
record ChatTurn(
        BotSessionHolder.Session session, ChatType chatType, String targetId,
        String chatId, BotEvent event, AiSource source) {

    /**
     * 由触发事件与来源构建单轮数据。
     * <p>Builds the turn data from the triggering event and source.
     *
     * @param client the outbound port
     * @param event  the triggering event
     * @param source the trigger source
     * @return the turn data
     */
    static ChatTurn of(BotClient client, BotEvent event, AiSource source) {
        BotSessionHolder.Session session = new BotSessionHolder.Session(event.selfId(), client);
        return event instanceof GroupEvent e
                ? new ChatTurn(session, ChatType.GROUP, e.groupId(),
                        ChatIds.ofGroup(e.groupId()), event, source)
                : new ChatTurn(session, ChatType.PRIVATE, event.userId(),
                        ChatIds.ofPrivate(event.userId()), event, source);
    }
}
