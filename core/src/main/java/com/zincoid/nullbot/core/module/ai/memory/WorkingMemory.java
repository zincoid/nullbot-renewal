package com.zincoid.nullbot.core.module.ai.memory;

import com.zincoid.nullbot.api.ai.message.AiMsg;
import com.zincoid.nullbot.core.module.content.MessageService;
import com.zincoid.nullbot.core.module.identity.UserLabels;
import com.zincoid.nullbot.core.platform.persistence.enums.MessageRole;
import com.zincoid.nullbot.core.platform.persistence.po.Message;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 读取会话中尚未压缩的消息，并标记为已读。
 * <p>Reads uncompacted messages and marks them as read.</p>
 */
@Component
@RequiredArgsConstructor
public class WorkingMemory {

    private final MessageService messageService;

    /**
     * 在会话锁内读取未压缩消息，并将其中的未读消息标为已读。
     * <p>Reads uncompacted messages under the chat lock and marks unread messages as read.</p>
     *
     * @param chatId the composite chat id
     * @return the model messages in chronological order
     */
    public List<AiMsg> read(String chatId) {
        return messageService.callLocked(chatId, () -> {
            List<Message> messages = messageService.getUncompacted(chatId);
            if (messages.isEmpty()) return List.of();
            messageService.markRead(messages.stream().map(Message::getId).toList());
            return messages.stream()
                    .map(WorkingMemory::toAiMsg)
                    .toList();
        });
    }

    /**
     * 把消息记录转换为模型消息：助手消息保留 reasoning，用户消息附带 ID 与昵称。
     * <p>Preserves assistant reasoning and labels user messages with their id and nickname.</p>
     *
     * @param message the message record
     * @return the model message
     */
    private static AiMsg toAiMsg(Message message) {
        String content = message.getContent();
        if (content == null || content.isEmpty()) {
            content = "(No content)";
        }
        if (message.getRole() == MessageRole.ASSISTANT) {
            return AiMsg.assistant(content).withReasoning(message.getReasoning());
        }
        String formatted = "[id=%s] %s: %s".formatted(
                message.getExternalId(),
                UserLabels.of(message.getSenderName(), message.getSenderId()),
                content
        );
        return AiMsg.user(formatted);
    }
}
