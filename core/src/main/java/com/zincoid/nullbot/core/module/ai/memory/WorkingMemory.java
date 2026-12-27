package com.zincoid.nullbot.core.module.ai.memory;

import com.zincoid.nullbot.core.module.ai.message.AiMsg;

import java.util.List;

/**
 * 工作记忆：按会话读取尚未压缩的原始对话消息。
 * <p>Working memory: reads uncompacted raw conversation messages per chat.</p>
 */
public interface WorkingMemory {

    /**
     * 读取会话中尚未压缩的历史，并标记为已读。
     * <p>Returns the uncompacted conversation history and marks it as read.</p>
     *
     * @param chatId chat identifier
     * @return the history, oldest first
     */
    List<AiMsg> read(String chatId);
}
