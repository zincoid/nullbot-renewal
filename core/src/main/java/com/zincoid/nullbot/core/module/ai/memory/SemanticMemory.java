package com.zincoid.nullbot.core.module.ai.memory;

import com.zincoid.nullbot.core.module.ai.context.ContextPacket;
import com.zincoid.nullbot.core.module.ai.context.TextPacket;
import com.zincoid.nullbot.core.platform.persistence.po.SemanticFact;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 将会话的近期事实整理为模型上下文。
 * <p>Formats recent facts as context for the model.</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SemanticMemory {

    private static final int CONTEXT_LIMIT = 16;

    private final MemoryService memoryService;

    /**
     * 将最近的语义记忆合并为上下文，读取失败时返回空列表。
     * <p>Combines recent semantic memories into context and returns an empty list if loading fails.</p>
     *
     * @param chatId the composite chat id
     * @return the context packet, if available
     */
    public List<ContextPacket> context(String chatId) {
        try {
            List<SemanticFact> memories = memoryService.latestSemantic(chatId, CONTEXT_LIMIT);
            if (memories.isEmpty()) return List.of();
            StringBuilder text = new StringBuilder("[Semantic memory]");
            for (SemanticFact memory : memories) {
                text.append("\n- id=").append(memory.getId())
                        .append(": ").append(memory.getContent());
            }
            return List.of(new TextPacket(text.toString()));
        } catch (RuntimeException e) {
            log.warn("Failed to load long-term memory: {}", e.getMessage());
            return List.of();
        }
    }
}
