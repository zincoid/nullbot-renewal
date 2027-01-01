package com.zincoid.nullbot.core.module.usage;

import com.zincoid.nullbot.api.exception.BotException;
import com.zincoid.nullbot.core.platform.persistence.enums.AiSource;
import com.zincoid.nullbot.core.platform.persistence.enums.ChatType;
import com.zincoid.nullbot.core.platform.persistence.mapper.AiUsageMapper;
import com.zincoid.nullbot.core.platform.persistence.row.AiUsageRankRow;
import com.zincoid.nullbot.core.platform.persistence.row.AiUsageSummaryRow;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.List;

/**
 * AI 使用记录服务：按天累加 AI 调用的次数与 token。
 * <p>AI usage service: accumulates daily AI invocation counts and tokens.</p>
 */
@Service
@RequiredArgsConstructor
public class AiUsageService {

    private static final String SYSTEM_USER = "System";

    private final AiUsageMapper mapper;

    // ════ Increase ════════════════

    /**
     * 将一次带触发用户的 AI 调用累加到当天的统计。
     * <p>Adds one AI invocation with a triggering user to the current day's statistics.</p>
     *
     * @param chatType     the chat type
     * @param targetId     the raw platform id of the group or user
     * @param userId       the platform id of the user who triggered the call
     * @param source       the invocation source
     * @param inputTokens  the input token count, nullable
     * @param outputTokens the output token count, nullable
     */
    public void increase(
            ChatType chatType, String targetId, String userId, AiSource source,
            Integer inputTokens, Integer outputTokens) {
        UsageValidation.requireCaller(chatType, targetId, userId);
        if (source == null) throw BotException.invalid("Missing key: source");
        boolean matches = switch (source) {
            case GROUP_CHAT, GROUP_AUTO_CHAT, GROUP_POKE -> chatType == ChatType.GROUP;
            case PRIVATE_CHAT, PRIVATE_POKE -> chatType == ChatType.PRIVATE;
            case COMPACT -> false;
        };
        if (!matches) throw BotException.invalid("Invalid source for a user-triggered " + chatType + " turn");
        recordUsage(chatType, targetId, userId, source, inputTokens, outputTokens);
    }

    /**
     * 将记忆压缩计入原会话，用 System 标记无触发用户的调用。
     * <p>Records memory compaction under System in the original chat.</p>
     *
     * @param chatType     the chat type
     * @param targetId     the raw platform id of the group or user
     * @param source       the invocation source, which must be {@link AiSource#COMPACT}
     * @param inputTokens  the input token count, nullable
     * @param outputTokens the output token count, nullable
     */
    public void increase(
            ChatType chatType, String targetId, AiSource source,
            Integer inputTokens, Integer outputTokens) {
        UsageValidation.requireTarget(chatType, targetId);
        if (source != AiSource.COMPACT) throw BotException.invalid("Only compaction can omit the triggering user");
        recordUsage(chatType, targetId, SYSTEM_USER, source, inputTokens, outputTokens);
    }

    // ════ Stats ═══════════════════

    /**
     * 统计全量 AI 用量。
     * <p>Counts the all-time AI usage.</p>
     *
     * @return the all-time AI usage
     */
    public Total total() {
        AiUsageSummaryRow row = mapper.total();
        return row == null
                ? new Total(0, 0, 0)
                : new Total(count(row.getTotal()), count(row.getInputTokens()),
                        count(row.getOutputTokens()));
    }

    /**
     * 汇总指定日期范围内的 AI 用量。
     * <p>Summarizes AI usage in the date range.</p>
     *
     * @param start the inclusive start date
     * @param end   the inclusive end date
     * @param limit the maximum size of each ranking
     * @return the AI usage statistics
     */
    public Stats stats(LocalDate start, LocalDate end, int limit) {
        if (start == null || end == null) throw BotException.invalid("Missing key: range");
        if (start.isAfter(end)) throw BotException.invalid("Invalid range: " + start + " > " + end);
        int top = Math.clamp(limit, 1, 50);
        AiUsageSummaryRow summary = mapper.summary(start, end);
        List<Daily> daily = mapper.daily(start, end).stream()
                .map(row -> new Daily(
                        row.getDay(),
                        count(row.getCount()),
                        count(row.getInputTokens()),
                        count(row.getOutputTokens())))
                .toList();
        List<Rank> triggers = mapper.triggers(start, end).stream()
                .map(row -> rank(
                        sourceKey(row.getSource()),
                        row.getCount(),
                        row.getInputTokens(),
                        row.getOutputTokens()))
                .toList();
        List<Rank> topGroups = ranks(mapper.groups(start, end, top));
        List<Rank> topUsers = ranks(mapper.users(start, end, top));
        long total = summary == null ? 0 : count(summary.getTotal());
        long inputTokens = summary == null ? 0 : count(summary.getInputTokens());
        long outputTokens = summary == null ? 0 : count(summary.getOutputTokens());
        long users = summary == null ? 0 : count(summary.getUsers());
        long groups = summary == null ? 0 : count(summary.getGroups());
        return new Stats(total, inputTokens, outputTokens, users, groups, daily, triggers, topGroups, topUsers);
    }

    // ════ Helpers ═════════════════

    private void recordUsage(
            ChatType chatType, String targetId, String userId, AiSource source,
            Integer inputTokens, Integer outputTokens) {
        if ((inputTokens != null && inputTokens < 0) || (outputTokens != null && outputTokens < 0)) {
            throw BotException.invalid("Token counts must not be negative");
        }
        mapper.increase(LocalDate.now(), chatType, targetId, userId, source, inputTokens, outputTokens);
    }

    private static List<Rank> ranks(List<AiUsageRankRow> rows) {
        return rows.stream()
                .map(row -> rank(row.getKey(), row.getCount(), row.getInputTokens(), row.getOutputTokens()))
                .toList();
    }

    private static Rank rank(String key, Long count, Long inputTokens, Long outputTokens) {
        return new Rank(key, count(count), count(inputTokens), count(outputTokens));
    }

    private static String sourceKey(AiSource source) {
        return source == null ? null : source.getLabel();
    }

    private static long count(Long value) {
        return value == null ? 0 : value;
    }

    // ════ Records ═════════════════

    /**
     * 单日 AI 用量。
     * <p>AI usage of a single day.</p>
     *
     * @param day          the date
     * @param count        the AI call count
     * @param inputTokens  the input token count
     * @param outputTokens the output token count
     */
    public record Daily(LocalDate day, long count, long inputTokens, long outputTokens) {
    }

    /**
     * AI 用量排行项。
     * <p>AI usage ranking entry.</p>
     *
     * @param key          the source label, group id, or user id
     * @param count        the AI call count
     * @param inputTokens  the input token count
     * @param outputTokens the output token count
     */
    public record Rank(String key, long count, long inputTokens, long outputTokens) {
    }

    /**
     * AI 用量统计结果。
     * <p>AI usage statistics result.</p>
     *
     * @param total        the total AI call count
     * @param inputTokens  the total input token count
     * @param outputTokens the total output token count
     * @param users        the number of distinct active users
     * @param groups       the number of distinct active groups, excluding private chats
     * @param daily        the daily usage rows for days with data
     * @param triggers     the invocation source ranking
     * @param topGroups    the top groups
     * @param topUsers     the top users
     */
    public record Stats(long total, long inputTokens, long outputTokens, long users, long groups,
                        List<Daily> daily, List<Rank> triggers,
                        List<Rank> topGroups, List<Rank> topUsers) {
    }

    /**
     * 全量 AI 用量。
     * <p>All-time AI usage.</p>
     *
     * @param count        the total AI call count
     * @param inputTokens  the total input token count
     * @param outputTokens the total output token count
     */
    public record Total(long count, long inputTokens, long outputTokens) {
    }
}
