package com.zincoid.nullbot.core.module.usage;

import com.zincoid.nullbot.core.platform.exception.BotException;
import com.zincoid.nullbot.core.platform.persistence.enums.ChatType;
import com.zincoid.nullbot.core.platform.persistence.mapper.CmdUsageMapper;
import com.zincoid.nullbot.core.platform.persistence.row.CmdUsageRankRow;
import com.zincoid.nullbot.core.platform.persistence.row.CmdUsageSummaryRow;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.List;

/**
 * 指令用量服务：按天累积使用次数。
 * <p>Command usage service: accumulates daily usage counts.</p>
 */
@Service
@RequiredArgsConstructor
public class CmdUsageService {

    private final CmdUsageMapper mapper;

    // ════ Increase ════════════════

    /**
     * 增加一次指令使用计数。
     * <p>Increases the command usage count by one.</p>
     *
     * @param chatType chat type
     * @param targetId raw group or user platform id
     * @param userId   operator platform user id
     * @param cmd      command name
     */
    public void increase(ChatType chatType, String targetId, String userId, String cmd) {
        if (chatType == null) throw BotException.invalid("Missing key: chatType");
        if (targetId == null || targetId.isBlank()) throw BotException.invalid("Missing key: targetId");
        if (userId == null || userId.isBlank()) throw BotException.invalid("Missing key: userId");
        if (cmd == null || cmd.isBlank()) throw BotException.invalid("Missing key: cmd");
        mapper.increase(LocalDate.now(), chatType, targetId, userId, cmd);
    }

    // ════ Stats ═══════════════════

    /**
     * 统计指定用户的历史总用量。
     * <p>Counts the all-time total usage of the given user.</p>
     *
     * @param userId the platform user id
     * @return the total usage count
     */
    public long total(String userId) {
        if (userId == null || userId.isBlank()) throw BotException.invalid("Missing key: userId");
        return mapper.totalByUser(userId);
    }

    /**
     * 统计全量指令用量。
     * <p>Counts the all-time command usage.</p>
     *
     * @return the all-time usage count
     */
    public long total() {
        return mapper.total();
    }

    /**
     * 汇总指定日期范围内的用量。
     * <p>Summarizes usage in the date range.</p>
     *
     * @param start inclusive start date
     * @param end   inclusive end date
     * @param limit maximum size of each ranking
     * @return the usage statistics
     */
    public Stats stats(LocalDate start, LocalDate end, int limit) {
        if (start == null || end == null) throw BotException.invalid("Missing key: range");
        if (start.isAfter(end)) throw BotException.invalid("Invalid range: " + start + " > " + end);
        int top = Math.clamp(limit, 1, 50);
        CmdUsageSummaryRow summary = mapper.summary(start, end);
        List<Daily> daily = mapper.daily(start, end).stream()
                .map(row -> new Daily(row.getDay(), count(row.getCount())))
                .toList();
        List<Rank> cmds = ranks(mapper.cmds(start, end, top));
        List<Rank> topGroups = ranks(mapper.groups(start, end, top));
        List<Rank> topUsers = ranks(mapper.users(start, end, top));
        long total = summary == null ? 0 : count(summary.getTotal());
        long users = summary == null ? 0 : count(summary.getUsers());
        long groups = summary == null ? 0 : count(summary.getGroups());
        return new Stats(total, users, groups, daily, cmds, topGroups, topUsers);
    }

    // ════ Helpers ═════════════════

    private static List<Rank> ranks(List<CmdUsageRankRow> rows) {
        return rows.stream()
                .map(row -> new Rank(row.getName(), count(row.getCount())))
                .toList();
    }

    private static long count(Long value) {
        return value == null ? 0 : value;
    }

    // ════ Records ═════════════════

    /**
     * 单日用量。
     * <p>Usage of a single day.</p>
     *
     * @param day   the date
     * @param count the usage count
     */
    public record Daily(LocalDate day, long count) {
    }

    /**
     * 用量排行项。
     * <p>Usage ranking entry.</p>
     *
     * @param key   the command name, group id, or user id
     * @param count the usage count
     */
    public record Rank(String key, long count) {
    }

    /**
     * 用量统计结果。
     * <p>Usage statistics result.</p>
     *
     * @param total     total usage count
     * @param users     distinct active users
     * @param groups    distinct active groups, excluding private chat
     * @param daily     daily usage rows with data
     * @param cmds      top commands
     * @param topGroups top groups
     * @param topUsers  top users
     */
    public record Stats(long total, long users, long groups, List<Daily> daily,
                        List<Rank> cmds, List<Rank> topGroups, List<Rank> topUsers) {
    }
}
