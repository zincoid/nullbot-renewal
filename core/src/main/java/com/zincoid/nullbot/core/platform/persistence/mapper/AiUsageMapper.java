package com.zincoid.nullbot.core.platform.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.zincoid.nullbot.core.platform.persistence.enums.AiSource;
import com.zincoid.nullbot.core.platform.persistence.enums.ChatType;
import com.zincoid.nullbot.core.platform.persistence.po.AiUsage;
import com.zincoid.nullbot.core.platform.persistence.row.AiUsageDailyRow;
import com.zincoid.nullbot.core.platform.persistence.row.AiUsageRankRow;
import com.zincoid.nullbot.core.platform.persistence.row.AiUsageSummaryRow;
import com.zincoid.nullbot.core.platform.persistence.row.AiUsageTriggerRow;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDate;
import java.util.List;

/**
 * 按天累加 AI 调用和用量，支持按来源、用户和会话统计。
 * <p>Accumulates daily AI usage and aggregates it by source, user and chat.</p>
 */
@Mapper
public interface AiUsageMapper extends BaseMapper<AiUsage> {

    /**
     * 增加一次 AI 调用的计数与 token，同一天同会话同用户同来源累加。
     * <p>Increases the AI invocation count and tokens for the same day, chat, user, and source.</p>
     *
     * @param time         the statistics date
     * @param chatType     the chat type
     * @param targetId     the raw platform id of the group or user
     * @param userId       the platform id of the user who triggered the call
     * @param source       the invocation source
     * @param inputTokens  the input token count, nullable
     * @param outputTokens the output token count, nullable
     */
    void increase(
            @Param("time") LocalDate time,
            @Param("chatType") ChatType chatType,
            @Param("targetId") String targetId,
            @Param("userId") String userId,
            @Param("source") AiSource source,
            @Param("inputTokens") Integer inputTokens,
            @Param("outputTokens") Integer outputTokens);

    /**
     * 汇总区间用量，计算活跃用户数时排除记忆压缩（{@link AiSource#COMPACT}）。
     * <p>Summarizes usage in the date range, excluding memory compaction from the active user count.</p>
     *
     * @param start the inclusive start date
     * @param end   the inclusive end date
     * @return the summary row
     */
    @Select("""
            SELECT COALESCE(SUM(`count`), 0) AS `total`,
                   COALESCE(SUM(`input_tokens`), 0) AS `inputTokens`,
                   COALESCE(SUM(`output_tokens`), 0) AS `outputTokens`,
                   COUNT(DISTINCT CASE WHEN `source` <> 5 THEN `user_id` END) AS `users`,
                   COUNT(DISTINCT CASE WHEN `chat_type` = 0 THEN `target_id` END) AS `groups`
            FROM `ai_usage`
            WHERE `time` BETWEEN #{start} AND #{end}
            """)
    AiUsageSummaryRow summary(@Param("start") LocalDate start, @Param("end") LocalDate end);

    /**
     * 汇总全量 AI 用量。
     * <p>Summarizes the all-time AI usage.</p>
     *
     * @return the all-time summary row
     */
    @Select("""
            SELECT COALESCE(SUM(`count`), 0) AS `total`,
                   COALESCE(SUM(`input_tokens`), 0) AS `inputTokens`,
                   COALESCE(SUM(`output_tokens`), 0) AS `outputTokens`
            FROM `ai_usage`
            """)
    AiUsageSummaryRow total();

    /**
     * 按天汇总指定日期范围内的 AI 调用与 token。
     * <p>Summarizes AI invocations and tokens per day in the date range.</p>
     *
     * @param start the inclusive start date
     * @param end   the inclusive end date
     * @return the daily rows, oldest first
     */
    @Select("""
            SELECT `time` AS `day`,
                   COALESCE(SUM(`count`), 0) AS `count`,
                   COALESCE(SUM(`input_tokens`), 0) AS `inputTokens`,
                   COALESCE(SUM(`output_tokens`), 0) AS `outputTokens`
            FROM `ai_usage`
            WHERE `time` BETWEEN #{start} AND #{end}
            GROUP BY `time`
            ORDER BY `time`
            """)
    List<AiUsageDailyRow> daily(@Param("start") LocalDate start, @Param("end") LocalDate end);

    /**
     * 汇总指定日期范围内的调用来源。
     * <p>Summarizes invocation sources in the date range.</p>
     *
     * @param start the inclusive start date
     * @param end   the inclusive end date
     * @return the source rows
     */
    @Select("""
            SELECT `source`,
                   COALESCE(SUM(`count`), 0) AS `count`,
                   COALESCE(SUM(`input_tokens`), 0) AS `inputTokens`,
                   COALESCE(SUM(`output_tokens`), 0) AS `outputTokens`
            FROM `ai_usage`
            WHERE `time` BETWEEN #{start} AND #{end}
            GROUP BY `source`
            ORDER BY `count` DESC, `source`
            """)
    List<AiUsageTriggerRow> triggers(@Param("start") LocalDate start, @Param("end") LocalDate end);

    /**
     * 汇总指定日期范围内使用最多的群。
     * <p>Summarizes the most active groups in the date range.</p>
     *
     * @param start the inclusive start date
     * @param end   the inclusive end date
     * @param limit the maximum number of rows
     * @return the group ranking rows
     */
    @Select("""
            SELECT `target_id` AS `key`,
                   COALESCE(SUM(`count`), 0) AS `count`,
                   COALESCE(SUM(`input_tokens`), 0) AS `inputTokens`,
                   COALESCE(SUM(`output_tokens`), 0) AS `outputTokens`
            FROM `ai_usage`
            WHERE `chat_type` = 0
              AND `time` BETWEEN #{start} AND #{end}
            GROUP BY `target_id`
            ORDER BY `count` DESC, `key`
            LIMIT #{limit}
            """)
    List<AiUsageRankRow> groups(@Param("start") LocalDate start,
                                @Param("end") LocalDate end,
                                @Param("limit") int limit);

    /**
     * 按用户汇总区间用量，排除记忆压缩。
     * <p>Ranks users by usage in the date range, excluding memory compaction.</p>
     *
     * @param start the inclusive start date
     * @param end   the inclusive end date
     * @param limit the maximum number of rows
     * @return the user ranking rows
     */
    @Select("""
            SELECT `user_id` AS `key`,
                   COALESCE(SUM(`count`), 0) AS `count`,
                   COALESCE(SUM(`input_tokens`), 0) AS `inputTokens`,
                   COALESCE(SUM(`output_tokens`), 0) AS `outputTokens`
            FROM `ai_usage`
            WHERE `time` BETWEEN #{start} AND #{end}
              AND `source` <> 5
            GROUP BY `user_id`
            ORDER BY `count` DESC, `key`
            LIMIT #{limit}
            """)
    List<AiUsageRankRow> users(@Param("start") LocalDate start,
                               @Param("end") LocalDate end,
                               @Param("limit") int limit);
}
