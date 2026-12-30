package com.zincoid.nullbot.core.platform.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.zincoid.nullbot.core.platform.persistence.po.EpisodicSummary;
import com.zincoid.nullbot.core.platform.persistence.row.MemoryChatRow;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface EpisodicSummaryMapper extends BaseMapper<EpisodicSummary> {

    /**
     * 合并两类记忆的会话统计，保留只有摘要或只有事实的会话。
     * <p>Combines counts and latest updates for chats with either kind of memory.</p>
     */
    @Select("""
            SELECT chat_type, target_id, SUM(episodic) AS episodic, SUM(semantic) AS semantic,
                   MAX(last_at) AS lastAt
            FROM (
                SELECT chat_type, target_id, 1 AS episodic, 0 AS semantic, updated_at AS last_at
                FROM episodic_memory
                UNION ALL
                SELECT chat_type, target_id, 0, COUNT(*), MAX(updated_at)
                FROM semantic_memory
                GROUP BY chat_type, target_id
            ) AS memories
            GROUP BY chat_type, target_id
            ORDER BY lastAt DESC, chat_type, target_id
            """)
    List<MemoryChatRow> chats();
}
