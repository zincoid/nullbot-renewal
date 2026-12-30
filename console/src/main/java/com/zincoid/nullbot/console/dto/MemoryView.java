package com.zincoid.nullbot.console.dto;

import com.zincoid.nullbot.core.platform.persistence.po.EpisodicSummary;
import com.zincoid.nullbot.core.platform.persistence.po.SemanticFact;

import java.time.LocalDateTime;

/**
 * 控制台记忆视图。
 * <p>Console view of one AI memory record.</p>
 *
 * @param id        the memory id
 * @param type      the memory type label
 * @param content   the memory content
 * @param createdAt the creation time
 * @param updatedAt the update time
 */
public record MemoryView(
        Long id,
        String type,
        String content,
        LocalDateTime createdAt,
        LocalDateTime updatedAt) {

    public static MemoryView of(EpisodicSummary summary) {
        return new MemoryView(summary.getId(), "episodic", summary.getContent(),
                summary.getCreatedAt(), summary.getUpdatedAt());
    }

    public static MemoryView of(SemanticFact fact) {
        return new MemoryView(fact.getId(), "semantic", fact.getContent(), fact.getCreatedAt(), fact.getUpdatedAt());
    }
}
