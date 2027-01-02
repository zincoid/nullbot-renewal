package com.zincoid.nullbot.adapter.qq.gateway;

import com.fasterxml.jackson.databind.JsonNode;
import com.zincoid.nullbot.adapter.qq.QqIds;
import com.zincoid.nullbot.adapter.qq.QqJson;
import com.zincoid.nullbot.adapter.qq.QqMessageIndex;
import com.zincoid.nullbot.adapter.qq.QqTarget;
import com.zincoid.nullbot.adapter.qq.QqText;
import com.zincoid.nullbot.adapter.qq.client.QqClientFactory;
import com.zincoid.nullbot.adapter.qq.model.QqModels;
import com.zincoid.nullbot.spi.event.GroupJoinEvent;
import com.zincoid.nullbot.spi.event.GroupLeaveEvent;
import com.zincoid.nullbot.spi.event.GroupMsgEvent;
import com.zincoid.nullbot.spi.event.MsgEvent;
import com.zincoid.nullbot.spi.event.PrivateMsgEvent;
import com.zincoid.nullbot.spi.model.MsgDetail;
import com.zincoid.nullbot.spi.port.BotServer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * QQ 入站适配器：将群聊消息、私聊消息和群成员变动转换为 SPI 事件。消息经索引去重后交给 {@link BotServer}。
 * <p>QQ inbound adapter: maps group messages, private messages and membership changes to SPI events.
 * The message index filters duplicate messages before dispatch to {@link BotServer}.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class QqInbound {

    private final QqMessageIndex index;
    private final QqClientFactory clients;
    private final BotServer server;
    private final QqQuoteResolver quotes;

    /**
     * 处理群消息。
     * <p>Handles a group message.
     *
     * @param node    the event data
     * @param selfId  the bot account id
     * @param atEvent whether the event is a dedicated @-bot event
     */
    public void handleGroup(JsonNode node, String selfId, boolean atEvent) {
        if (QqText.isBlank(selfId)) return;
        QqModels.GroupMessage data = QqJson.read(node, QqModels.GroupMessage.class);
        if (data == null || QqText.isBlank(data.id()) || QqText.isBlank(data.groupOpenid())) {
            return;
        }
        if (skip(data.author(), selfId)) return;
        String shortId = QqIds.shortId(data.id());
        QqTarget target = new QqTarget(true, data.groupOpenid());
        QqQuote quote = resolveQuote(data.messageScene(), data.msgElements(), data.messageType(),
                data.id(), target, selfId);
        GroupMsgEvent event = atEvent
                ? QqMapper.groupAt(data, selfId, shortId, quote == null ? null : quote.shortId())
                : QqMapper.groupFull(data, selfId, shortId, quote == null ? null : quote.shortId());
        if (event == null) return;
        rememberNames(data.author(), data.mentions());
        publish(selfId, target, data.id(), shortId, data.messageScene(), event);
    }

    /**
     * 处理 C2C 私聊消息。
     * <p>Handles a C2C private message.
     *
     * @param node   the event data
     * @param selfId the bot account id
     */
    public void handleC2c(JsonNode node, String selfId) {
        if (QqText.isBlank(selfId)) return;
        QqModels.C2cMessage data = QqJson.read(node, QqModels.C2cMessage.class);
        if (data == null || QqText.isBlank(data.id()) || data.author() == null) {
            return;
        }
        if (skip(data.author(), selfId)) return;
        String userId = QqText.firstNonBlank(data.author().userOpenid(), data.author().id());
        if (QqText.isBlank(userId)) return;
        String shortId = QqIds.shortId(data.id());
        QqTarget target = new QqTarget(false, userId);
        QqQuote quote = resolveQuote(data.messageScene(), data.msgElements(), data.messageType(),
                data.id(), target, selfId);
        PrivateMsgEvent event = QqMapper.c2c(data, selfId, shortId,
                quote == null ? null : quote.shortId());
        if (event == null) return;
        rememberNames(data.author(), data.mentions());
        publish(selfId, target, data.id(), shortId, data.messageScene(), event);
    }

    /**
     * 处理群成员加入事件。
     * <p>Handles a group member join event.
     *
     * @param node   the event data
     * @param selfId the bot account id
     */
    public void handleMemberAdd(JsonNode node, String selfId) {
        QqModels.GroupMember data = member(node, selfId);
        if (data == null) return;
        server.handle(clients.create(selfId, new QqTarget(true, data.groupOpenid())),
                new GroupJoinEvent(selfId, data.groupOpenid(), data.memberOpenid(),
                        data.memberOpenid()));
    }

    /**
     * 处理群成员退出事件。
     * <p>Handles a group member leave event.
     *
     * @param node   the event data
     * @param selfId the bot account id
     */
    public void handleMemberRemove(JsonNode node, String selfId) {
        QqModels.GroupMember data = member(node, selfId);
        if (data == null) return;
        server.handle(clients.create(selfId, new QqTarget(true, data.groupOpenid())),
                new GroupLeaveEvent(selfId, data.groupOpenid(), data.memberOpenid(),
                        data.memberOpenid(), false));
    }

    private void publish(
            String selfId, QqTarget target, String actualId, String shortId,
            JsonNode scene, MsgEvent event) {
        MsgDetail detail = new MsgDetail(shortId, event.userId(), event.nickname(), event.content());
        index.rememberIndex(QqScenes.selfIndex(scene), shortId);
        if (!index.remember(actualId, target, detail)) return;
        server.handle(clients.create(selfId, target), event);
    }

    private QqModels.GroupMember member(JsonNode node, String selfId) {
        if (QqText.isBlank(selfId)) return null;
        QqModels.GroupMember data = QqJson.read(node, QqModels.GroupMember.class);
        if (data == null || QqText.isBlank(data.groupOpenid())
                || QqText.isBlank(data.memberOpenid())) {
            return null;
        }
        return data;
    }

    private QqQuote resolveQuote(
            JsonNode scene, JsonNode elements, Integer messageType,
            String currentId, QqTarget target, String selfId) {
        try {
            return quotes.resolve(scene, elements, messageType, currentId, target, selfId);
        } catch (RuntimeException e) {
            log.warn("QQ quote resolve failed: {}", e.getMessage());
            return null;
        }
    }

    private boolean skip(QqModels.Author author, String selfId) {
        if (author == null || Boolean.TRUE.equals(author.bot())) return true;
        return selfId != null
                && (selfId.equals(author.id())
                || selfId.equals(author.memberOpenid())
                || selfId.equals(author.userOpenid()));
    }

    private void rememberNames(QqModels.Author author, List<QqModels.Mention> mentions) {
        if (author != null) {
            index.rememberUser(author.id(), author.username());
            index.rememberUser(author.memberOpenid(), author.username());
            index.rememberUser(author.userOpenid(), author.username());
        }
        if (mentions != null) {
            for (QqModels.Mention mention : mentions) {
                if (mention == null) continue;
                index.rememberUser(mention.id(), mention.username());
                index.rememberUser(mention.memberOpenid(), mention.username());
                index.rememberUser(mention.userOpenid(), mention.username());
            }
        }
    }
}
