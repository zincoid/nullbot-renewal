package com.zincoid.nullbot.core.module.ai.memory;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.zincoid.nullbot.api.exception.BotException;
import com.zincoid.nullbot.core.module.identity.ChatIds;
import com.zincoid.nullbot.core.platform.persistence.DbErrors;
import com.zincoid.nullbot.core.platform.persistence.mapper.EpisodicSummaryMapper;
import com.zincoid.nullbot.core.platform.persistence.mapper.SemanticFactMapper;
import com.zincoid.nullbot.core.platform.persistence.po.EpisodicSummary;
import com.zincoid.nullbot.core.platform.persistence.po.SemanticFact;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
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

    private final EpisodicSummaryMapper summaries;
    private final SemanticFactMapper facts;

    // ════ Episodic ════════════════

    /**
     * 读取会话的情景摘要。
     * <p>Reads the episodic summary of the chat.</p>
     *
     * @param chatId the composite chat id
     * @return the summary, or null when absent
     */
    public EpisodicSummary getEpisodic(String chatId) {
        return summaries.selectOne(summaryIn(chatId));
    }

    public void clearEpisodic(String chatId) {
        summaries.delete(summaryIn(chatId));
    }

    // ════ Semantic ════════════════

    /**
     * 读取最近的语义记忆。
     * <p>Reads the latest semantic memories.</p>
     *
     * @param chatId the composite chat id
     * @param limit  the maximum number of records
     * @return the memories, newest first
     */
    public List<SemanticFact> latestSemantic(String chatId, int limit) {
        return searchSemantic(chatId, null, limit);
    }

    /**
     * 读取会话的语义记忆，最多返回 500 条，供控制台管理页使用。
     * <p>Reads the semantic memories of the chat, returning at most 500 records for the console page.</p>
     *
     * @param chatId the composite chat id
     * @return the memories, newest first
     */
    public List<SemanticFact> listSemantic(String chatId) {
        return querySemantic(chatId, null, CONSOLE_SEMANTIC_LIMIT);
    }

    /**
     * 在语义记忆中按关键词搜索。
     * <p>Searches semantic memories by keyword.</p>
     *
     * @param chatId  the composite chat id
     * @param keyword the keyword
     * @param limit   the maximum number of records
     * @return the matching memories, newest first
     */
    public List<SemanticFact> searchSemantic(String chatId, String keyword, int limit) {
        return querySemantic(chatId, keyword, Math.clamp(limit, 1, MAX_SEMANTIC_LIMIT));
    }

    /**
     * 写入一条语义记忆，相同内容已存在时返回已有记录。
     * <p>Adds one semantic memory, returning the existing record when the same content is already present.</p>
     *
     * @param chatId  the composite chat id
     * @param content the memory content
     * @return the stored memory
     */
    @Transactional
    public SemanticFact addSemantic(String chatId, String content) {
        String targetId = ChatIds.requireTarget(chatId);
        String normalized = normalize(content);
        LocalDateTime now = LocalDateTime.now().truncatedTo(ChronoUnit.MILLIS);
        SemanticFact fact = SemanticFact.builder()
                .chatType(ChatIds.type(chatId))
                .targetId(targetId)
                .content(normalized)
                .createdAt(now)
                .updatedAt(now)
                .build();
        try {
            facts.insert(fact);
        } catch (DataAccessException e) {
            if (!DbErrors.isDuplicateKey(e)) throw e;
            SemanticFact existing = facts.selectStored(fact);
            if (existing == null) throw e;
            return existing;
        }
        log.info("Semantic fact added: chat={}, id={}", chatId, fact.getId());
        return fact;
    }

    /**
     * 在原记录上纠正事实，内容相同时保留更新时间。
     * <p>Corrects one fact in place and preserves its timestamp when the content is unchanged.</p>
     *
     * @return false if the chat has no fact with this id
     */
    @Transactional
    public boolean updateSemantic(String chatId, long id, String content) {
        String normalized = normalize(content);
        SemanticFact current = facts.selectOne(factsIn(chatId).eq(SemanticFact::getId, id));
        if (current == null) return false;
        if (current.getContent().equals(normalized)) return true;
        try {
            return facts.update(Wrappers.lambdaUpdate(SemanticFact.class)
                    .eq(SemanticFact::getId, id)
                    .eq(SemanticFact::getChatType, current.getChatType())
                    .eq(SemanticFact::getTargetId, current.getTargetId())
                    .set(SemanticFact::getContent, normalized)
                    .set(SemanticFact::getUpdatedAt, LocalDateTime.now().truncatedTo(ChronoUnit.MILLIS))) == 1;
        } catch (DataAccessException e) {
            if (!DbErrors.isDuplicateKey(e)) throw e;
            throw BotException.conflict("Another memory already contains this fact", e);
        }
    }

    /**
     * 删除一条语义记忆，不会删除情景摘要。
     * <p>Deletes one semantic memory; episodic summaries are never deleted.</p>
     *
     * @param chatId the composite chat id
     * @param id     the memory id
     * @return true when the memory was deleted
     */
    public boolean deleteSemantic(String chatId, long id) {
        return facts.delete(factsIn(chatId).eq(SemanticFact::getId, id)) == 1;
    }

    public void clearSemantic(String chatId) {
        facts.delete(factsIn(chatId));
    }

    /**
     * 按最近更新时间倒序列出有记忆的会话。
     * <p>Lists chats with memories by most recent update first.</p>
     *
     * @return the memory counts and latest update time for each chat
     */
    public List<ChatSummary> chats() {
        return summaries.chats().stream()
                .map(row -> new ChatSummary(
                        ChatIds.of(row.getChatType(), row.getTargetId()),
                        row.getEpisodic(),
                        row.getSemantic(),
                        row.getLastAt()))
                .toList();
    }

    /**
     * 在压缩事务中按生成前的快照写入，摘要已被清空或替换时放弃本次结果。
     * <p>Writes against the original snapshot so stale compaction cannot restore a cleared summary.</p>
     */
    boolean saveEpisodic(String chatId, EpisodicSummary previous, String content) {
        String targetId = ChatIds.requireTarget(chatId);
        if (content == null || content.isBlank()) throw BotException.invalid("Missing content");
        LocalDateTime now = LocalDateTime.now().truncatedTo(ChronoUnit.MILLIS);
        if (previous != null) {
            return summaries.update(Wrappers.lambdaUpdate(EpisodicSummary.class)
                    .eq(EpisodicSummary::getId, previous.getId())
                    .eq(EpisodicSummary::getChatType, ChatIds.type(chatId))
                    .eq(EpisodicSummary::getTargetId, targetId)
                    .eq(EpisodicSummary::getUpdatedAt, previous.getUpdatedAt())
                    .eq(EpisodicSummary::getContent, previous.getContent())
                    .set(EpisodicSummary::getContent, content)
                    .set(EpisodicSummary::getUpdatedAt, now)) == 1;
        }
        EpisodicSummary summary = EpisodicSummary.builder()
                .chatType(ChatIds.type(chatId))
                .targetId(targetId)
                .content(content)
                .createdAt(now)
                .updatedAt(now)
                .build();
        try {
            return summaries.insert(summary) == 1;
        } catch (DataAccessException e) {
            if (DbErrors.isDuplicateKey(e)) return false;
            throw e;
        }
    }

    private List<SemanticFact> querySemantic(String chatId, String keyword, int limit) {
        return facts.selectList(factsIn(chatId)
                .like(keyword != null && !keyword.isBlank(), SemanticFact::getContent, keyword)
                .orderByDesc(SemanticFact::getUpdatedAt)
                .orderByDesc(SemanticFact::getId)
                .last("LIMIT " + limit));
    }

    private static LambdaQueryWrapper<EpisodicSummary> summaryIn(String chatId) {
        return Wrappers.lambdaQuery(EpisodicSummary.class)
                .eq(EpisodicSummary::getChatType, ChatIds.type(chatId))
                .eq(EpisodicSummary::getTargetId, ChatIds.requireTarget(chatId));
    }

    private static LambdaQueryWrapper<SemanticFact> factsIn(String chatId) {
        return Wrappers.lambdaQuery(SemanticFact.class)
                .eq(SemanticFact::getChatType, ChatIds.type(chatId))
                .eq(SemanticFact::getTargetId, ChatIds.requireTarget(chatId));
    }

    private static String normalize(String content) {
        if (content == null || content.isBlank()) throw BotException.invalid("Missing content");
        String normalized = content.strip().replaceAll("\\s+", " ");
        if (normalized.length() > MAX_SEMANTIC_CONTENT) {
            throw BotException.invalid("Content too long: " + normalized.length());
        }
        return normalized;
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
