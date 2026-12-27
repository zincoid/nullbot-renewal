package com.zincoid.nullbot.core.module.ai.memory;

import com.zincoid.nullbot.core.module.config.ChatAiSettingsResolver;
import com.zincoid.nullbot.core.module.content.MessageService;
import com.zincoid.nullbot.core.module.memory.MemoryService;
import com.zincoid.nullbot.core.platform.persistence.po.Memory;
import com.zincoid.nullbot.core.platform.persistence.po.Message;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.Objects;

/**
 * 在模型调用前后分别读取、校验并提交摘要，等待模型时不占用锁或数据库连接。
 * <p>Reads and commits summary batches without holding a lock or a connection during model inference.</p>
 */
@Component
@RequiredArgsConstructor
class EpisodicCompactionStore {

    private final MessageService messages;
    private final MemoryService memories;
    private final ChatAiSettingsResolver settings;
    private final TransactionTemplate transactions;

    Memory current(String chatId) {
        return memories.getEpisodic(chatId);
    }

    Source claim(String chatId) {
        return messages.callLocked(chatId, () -> {
            if (!settings.resolve(chatId).episodicMemory()) return null;
            List<Message> read = messages.getRead(chatId);
            if (read.isEmpty()) return null;
            int count = Math.max(1, read.size() / 2);
            return new Source(current(chatId), List.copyOf(read.subList(0, count)));
        });
    }

    /**
     * 只有摘要和原始消息都未变化时才一起更新，避免过期结果恢复用户已清除的内容。
     * <p>Updates the summary and message states together only if the source data is still current.</p>
     *
     * @param chatId   the composite chat id
     * @param previous the summary used to build the prompt, if any
     * @param batch    the messages included in the prompt
     * @param summary  the model's new summary
     * @return true when the entire batch was committed
     */
    boolean commit(String chatId, Memory previous, List<Message> batch, String summary) {
        return messages.callLocked(chatId, () -> Boolean.TRUE.equals(transactions.execute(status -> {
            if (!settings.resolve(chatId).episodicMemory() || !Objects.equals(previous, current(chatId)))
                return false;
            if (!batch.equals(messages.getRead(chatId, batch.size()))) return false;
            List<String> ids = batch.stream().map(Message::getId).toList();
            if (messages.markCompacted(ids) != ids.size()) {
                status.setRollbackOnly();
                return false;
            }
            memories.putEpisodic(chatId, summary);
            return true;
        })));
    }

    // ════ Records ═════════════════

    record Source(Memory previous, List<Message> messages) {
    }
}
