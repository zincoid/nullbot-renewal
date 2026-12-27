package com.zincoid.nullbot.core.bot.account;

import com.zincoid.nullbot.core.module.message.MessageService;
import com.zincoid.nullbot.core.platform.exception.BotException;
import com.zincoid.nullbot.core.platform.persistence.enums.ChatType;
import com.zincoid.nullbot.core.platform.persistence.enums.MessageRole;
import com.zincoid.nullbot.core.platform.persistence.po.Message;
import com.zincoid.nullbot.core.platform.util.ChatIds;
import com.zincoid.nullbot.spi.model.MsgContent;
import com.zincoid.nullbot.spi.model.MsgSegment;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * 通过指定账号发送 AI 或控制台回复，并把文本记录到会话历史。
 * <p>Sends AI and console replies through one account and records their text in chat history.</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class BotMessenger {

    private final MessageService messages;

    // ════ Send ════════════════════

    /**
     * 平台发送成功后再写历史。缺少消息 ID 或写入失败时保留发送结果，避免重发。
     * <p>Records a delivered message when possible. A history failure must not cause a second send.</p>
     *
     * @param session   the account and outbound port for this reply
     * @param chatId    the composite chat id
     * @param message   the outbound message
     * @param reasoning optional reasoning for the assistant history
     * @return the platform receipt and whether the message was recorded
     */
    public Delivery send(BotHolder.Session session, String chatId, MsgContent message, String reasoning) {
        ChatType type = ChatIds.type(chatId);
        String target = ChatIds.rawId(chatId);
        if (type == null || target == null || target.isBlank())
            throw BotException.invalid("Unknown chat: " + chatId);
        if (session == null) throw BotException.unavailable("Bot offline");
        if (message == null) throw BotException.invalid("Missing message");

        String id = type == ChatType.GROUP
                ? session.client().sendGroupMsg(target, message)
                : session.client().sendPrivateMsg(target, message);
        if (id == null || id.isBlank()) {
            log.warn("Missing message id after send: chat={}", chatId);
            return new Delivery(null, false);
        }
        try {
            messages.record(Message.builder()
                    .id(id)
                    .chatId(chatId)
                    .userId(session.selfId())
                    .role(MessageRole.ASSISTANT)
                    .nickname("NullBot")
                    .content(memoryText(message))
                    .reasoning(reasoning)
                    .build());
            return new Delivery(id, true);
        } catch (RuntimeException e) {
            log.warn("Message sent but not recorded: chat={}, id={}", chatId, id, e);
            return new Delivery(id, false);
        }
    }

    // ════ Helpers ═════════════════

    // 历史只保留媒体类型，避免把下载地址或 Base64 原文带入模型上下文。
    private static String memoryText(MsgContent message) {
        StringBuilder text = new StringBuilder();
        for (MsgSegment segment : message.segments()) {
            switch (segment) {
                case MsgSegment.Text s -> text.append(s.text());
                case MsgSegment.Image _ -> text.append("(sent image)");
                case MsgSegment.Video _ -> text.append("(sent video)");
                case MsgSegment.Voice _ -> text.append("(sent voice)");
                case MsgSegment.At s -> text.append('@').append(s.userId());
                case MsgSegment.Reply s -> text.append("[Reply id=").append(s.messageId()).append(']');
                case MsgSegment.Face s -> text.append("[Face id=").append(s.id()).append(']');
                case MsgSegment.Raw _ -> text.append("[Unsupported]");
            }
        }
        return text.toString();
    }

    // ════ Records ═════════════════

    public record Delivery(String messageId, boolean stored) {
    }
}
