package com.zincoid.nullbot.core.bot.middleware;

import com.zincoid.nullbot.core.bot.account.BotNameResolver;
import com.zincoid.nullbot.core.module.content.MessageService;
import com.zincoid.nullbot.core.module.identity.UserLabels;
import com.zincoid.nullbot.core.platform.persistence.enums.ChatType;
import com.zincoid.nullbot.core.platform.persistence.enums.MessageRole;
import com.zincoid.nullbot.core.platform.persistence.po.Message;
import com.zincoid.nullbot.spi.event.BotEvent;
import com.zincoid.nullbot.spi.event.GroupMsgEvent;
import com.zincoid.nullbot.spi.event.GroupPokeEvent;
import com.zincoid.nullbot.spi.event.MsgEvent;
import com.zincoid.nullbot.spi.event.PokeEvent;
import com.zincoid.nullbot.spi.event.PrivateMsgEvent;
import com.zincoid.nullbot.spi.event.PrivatePokeEvent;
import com.zincoid.nullbot.spi.model.MsgSegment;
import com.zincoid.nullbot.spi.port.BotClient;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * 历史中间件：把消息事件记录进会话窗口，并落盘其中媒体附件。
 * <p>History middleware: records message events into the chat window, storing their media attachments.</p>
 */
@Slf4j
@Order(0)
@Component
@RequiredArgsConstructor
public class HistoryMiddleware implements Middleware {

    private final BotNameResolver nameResolver;
    private final MessageService messageService;

    /**
     * 记录消息与戳一戳，拦截已处理的重复投递。
     * <p>Records messages and pokes and stops redelivered messages before downstream processing.</p>
     *
     * @param client the outbound port
     * @param event  the inbound event
     * @param chain  the remaining middleware chain
     */
    @Override
    public void handle(BotClient client, BotEvent event, MiddlewareChain chain) {
        switch (event) {
            case GroupMsgEvent e -> recordMsg(client, e, ChatType.GROUP, e.groupId(), chain);
            case PrivateMsgEvent e -> recordMsg(client, e, ChatType.PRIVATE, e.userId(), chain);
            case GroupPokeEvent e -> recordPoke(client, e, ChatType.GROUP, e.groupId());
            case PrivatePokeEvent e -> recordPoke(client, e, ChatType.PRIVATE, e.userId());
            default -> {
            }
        }
        chain.doHandle(client, event);
    }

    private void recordMsg(
            BotClient client, MsgEvent event, ChatType type, String targetId, MiddlewareChain chain) {
        if (event.selfId().equals(event.userId())) return;
        StringBuilder content = new StringBuilder();
        List<MsgSegment.Image> images = new ArrayList<>();
        for (MsgSegment segment : event.content().segments()) {
            switch (segment) {
                case MsgSegment.Text s -> content.append(s.text());
                case MsgSegment.Image s -> {
                    content.append("[Image]");
                    images.add(s);
                }
                case MsgSegment.Video _ -> content.append("[Video]");
                case MsgSegment.Voice _ -> content.append("[Voice]");
                case MsgSegment.At s -> content.append(atText(client, event.selfId(), s.userId()));
                case MsgSegment.Reply s -> content.append("[Reply id=").append(s.messageId()).append("]");
                case MsgSegment.Face s -> content.append("[Face id=").append(s.id()).append("]");
                case MsgSegment.Raw s -> content.append("[Unsupported type=").append(s.type()).append("]");
            }
        }
        if (content.isEmpty()) return;
        Message message = Message.builder()
                .chatType(type)
                .targetId(targetId)
                .externalId(event.messageId())
                .senderId(event.userId())
                .senderName(event.nickname())
                .role(MessageRole.USER)
                .content(content.toString())
                .build();
        if (!messageService.record(message)) {
            chain.consume();
            return;
        }
        for (MsgSegment.Image image : images) {
            try {
                messageService.attach(message, image.url(), image.file());
            } catch (RuntimeException e) {
                log.warn("Failed to store attachment: message={}, user={}", message.getId(), event.userId(), e);
            }
        }
    }

    private void recordPoke(BotClient client, PokeEvent event, ChatType type, String targetId) {
        if (!event.selfId().equals(event.targetId())) return;
        if (event.selfId().equals(event.userId())) return;
        messageService.record(Message.builder()
                .chatType(type)
                .targetId(targetId)
                .externalId(UUID.randomUUID().toString())
                .senderId(event.userId())
                .senderName(nameResolver.userName(client, event.userId()))
                .role(MessageRole.USER)
                .content("[Rubbed you]")
                .build());
    }

    /**
     * 渲染提及段，昵称查询失败时回退为 ID。
     * <p>Renders a mention segment, falling back to the id when the nickname lookup fails.</p>
     *
     * @param client the outbound port
     * @param selfId the bot's platform user id
     * @param userId the mentioned platform user id
     * @return the rendered mention
     */
    private String atText(BotClient client, String selfId, String userId) {
        if (userId.equals(selfId)) return "@you";
        return "@" + UserLabels.of(nameResolver.userName(client, userId), userId);
    }
}
