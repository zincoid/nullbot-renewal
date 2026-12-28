package com.zincoid.nullbot.core.module.ai.memory;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.zincoid.nullbot.api.exception.BotException;
import com.zincoid.nullbot.core.platform.persistence.enums.MemoryType;
import com.zincoid.nullbot.core.platform.persistence.mapper.MemoryMapper;
import com.zincoid.nullbot.core.platform.persistence.po.Memory;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 维护会话的情景摘要和长期事实。
 * <p>Stores episodic summaries and semantic facts for each chat.</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MemoryService {

    private static final int MAX_SEMANTIC_CONTENT = 512;
    private static final int MAX_SEMANTIC_LIMIT = 64;
    private static final int CONSOLE_SEMANTIC_LIMIT = 500;

    private final MemoryMapper memoryMapper;

    // ════ Episodic ════════════════

    /**
     * 读取会话的情景摘要。
     * <p>Reads the episodic summary of the chat.</p>
     *
     * @param chatId chat identifier
     * @return the summary, or null when absent
     */
    public Memory getEpisodic(String chatId) {
        requireChatId(chatId);
        return queryEpisodic(chatId);
    }

    /**
     * 为会话创建摘要或替换现有摘要。
     * <p>Creates or replaces the summary for a chat.</p>
     *
     * @param chatId  chat identifier
     * @param content nonblank summary text
     */
    public void putEpisodic(String chatId, String content) {
        requireChatId(chatId);
        if (content == null || content.isBlank()) throw BotException.invalid("Missing content");
        LocalDateTime now = LocalDateTime.now();
        Memory existing = queryEpisodic(chatId);
        if (existing != null) {
            existing.setContent(content);
            existing.setUpdatedAt(now);
            if (memoryMapper.updateById(existing) == 0) {
                throw BotException.internal("Failed to update episodic memory");
            }
            log.info("Episodic memory updated: chat={}, id={}", chatId, existing.getId());
            return;
        }
        Memory memory = Memory.builder()
                .chatId(chatId)
                .type(MemoryType.EPISODIC)
                .content(content)
                .createdAt(now)
                .updatedAt(now)
                .build();
        if (memoryMapper.insert(memory) == 0) throw BotException.internal("Failed to save episodic memory");
        log.info("Episodic memory saved: chat={}, id={}", chatId, memory.getId());
    }

    public void clearEpisodic(String chatId) {
        clearByType(chatId, MemoryType.EPISODIC);
    }

    // ════ Semantic ════════════════

    /**
     * 读取最近的语义记忆。
     * <p>Reads the latest semantic memories.</p>
     *
     * @param chatId chat identifier
     * @param limit  the maximum number of records
     * @return the memories, newest first
     */
    public List<Memory> latestSemantic(String chatId, int limit) {
        return querySemantic(chatId, null, Math.clamp(limit, 1, MAX_SEMANTIC_LIMIT));
    }

    /**
     * 读取会话的语义记忆，最多返回 500 条，供控制台管理页使用。
     * <p>Reads the semantic memories of the chat, returning at most 500 records for the console page.</p>
     *
     * @param chatId chat identifier
     * @return the memories, newest first
     */
    public List<Memory> listSemantic(String chatId) {
        return querySemantic(chatId, null, CONSOLE_SEMANTIC_LIMIT);
    }

    /**
     * 在语义记忆中按关键词搜索。
     * <p>Searches semantic memories by keyword.</p>
     *
     * @param chatId  chat identifier
     * @param keyword the keyword
     * @param limit   the maximum number of records
     * @return the matching memories, newest first
     */
    public List<Memory> searchSemantic(String chatId, String keyword, int limit) {
        return querySemantic(chatId, keyword, Math.clamp(limit, 1, MAX_SEMANTIC_LIMIT));
    }

    /**
     * 写入一条语义记忆，相同内容已存在时返回已有记录。
     * <p>Adds one semantic memory, returning the existing record when the same content is already present.</p>
     *
     * @param chatId  chat identifier
     * @param content the memory content
     * @return the stored memory
     */
    public Memory addSemantic(String chatId, String content) {
        requireChatId(chatId);
        if (content == null || content.isBlank()) throw BotException.invalid("Missing content");
        String normalized = content.strip().replaceAll("\\s+", " ");
        if (normalized.length() > MAX_SEMANTIC_CONTENT) {
            throw BotException.invalid("Content too long: " + normalized.length());
        }
        Memory existing = memoryMapper.selectOne(Wrappers.lambdaQuery(Memory.class)
                .eq(Memory::getChatId, chatId)
                .eq(Memory::getType, MemoryType.SEMANTIC)
                .eq(Memory::getContent, normalized)
                .last("LIMIT 1"));
        if (existing != null) return existing;
        LocalDateTime now = LocalDateTime.now();
        Memory memory = Memory.builder()
                .chatId(chatId)
                .type(MemoryType.SEMANTIC)
                .content(normalized)
                .createdAt(now)
                .updatedAt(now)
                .build();
        if (memoryMapper.insert(memory) == 0) throw BotException.internal("Failed to save memory");
        log.info("Memory saved: chat={}, id={}", chatId, memory.getId());
        return memory;
    }

    /**
     * 删除一条语义记忆，不会删除情景摘要。
     * <p>Deletes one semantic memory; episodic summaries are never deleted.</p>
     *
     * @param chatId chat identifier
     * @param id     the memory id
     * @return true when the memory was deleted
     */
    public boolean deleteSemantic(String chatId, long id) {
        requireChatId(chatId);
        boolean removed = memoryMapper.delete(Wrappers.lambdaQuery(Memory.class)
                .eq(Memory::getId, id)
                .eq(Memory::getChatId, chatId)
                .eq(Memory::getType, MemoryType.SEMANTIC)) > 0;
        if (removed) {
            log.info("Memory deleted: chat={}, id={}", chatId, id);
        }
        return removed;
    }

    public void clearSemantic(String chatId) {
        clearByType(chatId, MemoryType.SEMANTIC);
    }

    /**
     * 按最近更新时间倒序列出有记忆的会话。
     * <p>Lists chats with memories by most recent update first.</p>
     *
     * @return memory counts and the latest update for each chat
     */
    public List<ChatSummary> chats() {
        return memoryMapper.chats().stream()
                .map(row -> new ChatSummary(
                        row.getChatId(),
                        count(row.getEpisodic()),
                        count(row.getSemantic()),
                        row.getLastAt()))
                .toList();
    }

    // ════ Helpers ═════════════════

    private Memory queryEpisodic(String chatId) {
        return memoryMapper.selectOne(Wrappers.lambdaQuery(Memory.class)
                .eq(Memory::getChatId, chatId)
                .eq(Memory::getType, MemoryType.EPISODIC)
                .orderByDesc(Memory::getCreatedAt)
                .orderByDesc(Memory::getId)
                .last("LIMIT 1"));
    }

    private List<Memory> querySemantic(String chatId, String keyword, int limit) {
        requireChatId(chatId);
        return memoryMapper.selectList(Wrappers.lambdaQuery(Memory.class)
                .eq(Memory::getChatId, chatId)
                .eq(Memory::getType, MemoryType.SEMANTIC)
                .like(keyword != null && !keyword.isBlank(), Memory::getContent, keyword)
                .orderByDesc(Memory::getCreatedAt)
                .orderByDesc(Memory::getId)
                .last("LIMIT " + limit));
    }

    private void clearByType(String chatId, MemoryType type) {
        requireChatId(chatId);
        boolean removed = memoryMapper.delete(Wrappers.lambdaQuery(Memory.class)
                .eq(Memory::getChatId, chatId)
                .eq(Memory::getType, type)) > 0;
        if (removed) {
            log.info("AI memory cleared: chat={}, type={}", chatId, type);
        }
    }

    private static long count(Long value) {
        return value == null ? 0 : value;
    }

    private static void requireChatId(String chatId) {
        if (chatId == null || chatId.isBlank()) throw BotException.invalid("Missing key: chatId");
    }

    /**
     * 会话记忆摘要：会话标识、情景摘要数、长期事实数与最近更新时间。
     * <p>Chat memory summary: chat identifier, episodic count, semantic count, and latest update time.</p>
     *
     * @param chatId   the composite chat id
     * @param episodic the episodic record count
     * @param semantic the semantic record count
     * @param lastAt   the latest memory update time
     */
    public record ChatSummary(String chatId, long episodic, long semantic, LocalDateTime lastAt) {
    }
}
