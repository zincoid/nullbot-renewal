package com.zincoid.nullbot.core.bot.aichat;

import com.zincoid.nullbot.api.ai.tool.ToolResult;
import com.zincoid.nullbot.core.bot.account.BotMessenger;
import com.zincoid.nullbot.core.module.content.MessageService;
import com.zincoid.nullbot.core.platform.persistence.enums.ChatType;
import com.zincoid.nullbot.spi.model.MsgContent;
import com.zincoid.nullbot.spi.model.MsgSegment;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * 执行当前会话的发送、撤回和禁言操作，并将助手回复写入会话记忆。
 * <p>Sends and recalls messages, manages group mutes and records assistant replies in chat memory.</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ChatActions {

    private static final int MAX_MUTE_MINUTES = 30 * 24 * 60;

    private final BotMessenger messenger;
    private final MessageService messages;

    /**
     * 发送工具构建的消息并返回工具调用结果。
     * <p>Sends a tool-built message and returns the tool result.</p>
     *
     * @param turn      the turn data
     * @param message   the outbound message
     * @param reasoning the reasoning content stored in memory, nullable
     * @return the delivery result
     */
    ToolResult send(ChatTurn turn, MsgContent message, String reasoning) {
        if (message == null || message.segments().stream().allMatch(
                segment -> segment instanceof MsgSegment.Text(String text) && text.isBlank())) {
            return ToolResult.error("Missing message content");
        }
        try {
            String messageId = deliver(turn, message, reasoning);
            return ToolResult.success(messageId == null
                    ? "Message sent"
                    : "Message sent: id=" + messageId);
        } catch (RuntimeException e) {
            log.warn("Message delivery failed: chat={}, cause={}", turn.chatId(), e.getClass().getSimpleName());
            return ToolResult.error("Failed to send message");
        }
    }

    /**
     * 发送消息并写入会话记忆，用简短说明代替媒体地址和原始数据。
     * <p>Sends the message and stores it in chat memory with short notes in place of media URLs and raw data.</p>
     *
     * @param turn      the turn data
     * @param message   the outbound message
     * @param reasoning the reasoning content stored in memory, nullable
     * @return the platform message id
     */
    String deliver(ChatTurn turn, MsgContent message, String reasoning) {
        return messenger.send(turn.session(), turn.chatId(), message, reasoning).messageId();
    }

    /**
     * 撤回一条消息。
     * <p>Recalls a message.</p>
     *
     * @param turn      the turn data
     * @param messageId the platform message id
     * @return the tool result
     */
    ToolResult recall(ChatTurn turn, String messageId) {
        if (messageId == null || messageId.isBlank()) {
            return ToolResult.error("Missing message id");
        }
        if (!messages.canRecall(turn.chatId(), messageId)) {
            return ToolResult.error("Message not found in this chat or ambiguous: " + messageId);
        }
        turn.session().client().recall(messageId);
        return ToolResult.success("Message recalled: " + messageId);
    }

    /**
     * 禁言或解除禁言当前群的成员。
     * <p>Mutes or unmutes a member of the current group.</p>
     *
     * @param turn    the turn data
     * @param userId  the target user's platform id
     * @param minutes the mute duration in minutes, or zero to unmute
     * @return the tool result
     */
    ToolResult mute(ChatTurn turn, String userId, int minutes) {
        if (turn.chatType() != ChatType.GROUP) {
            return ToolResult.error("Mute is only available in group chats");
        }
        if (userId == null || userId.isBlank()) {
            return ToolResult.error("Missing user");
        }
        if (userId.equals(turn.event().selfId())) return ToolResult.error("Cannot mute the bot");
        if (minutes < 0 || minutes > MAX_MUTE_MINUTES) {
            return ToolResult.error("Invalid minutes: " + minutes);
        }
        turn.session().client().mute(turn.targetId(), userId, minutes * 60);
        return ToolResult.success(minutes == 0
                ? "Unmuted: " + userId
                : "Muted: " + userId + " for " + minutes + " minute(s)");
    }
}
