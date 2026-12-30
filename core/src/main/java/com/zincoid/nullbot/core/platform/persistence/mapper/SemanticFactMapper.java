package com.zincoid.nullbot.core.platform.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.zincoid.nullbot.core.platform.persistence.po.SemanticFact;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface SemanticFactMapper extends BaseMapper<SemanticFact> {

    /**
     * 插入冲突后读取已保存的事实，避免 MySQL 可重复读沿用冲突前的快照。
     * <p>Reads the winning insert even when the transaction holds an older MySQL snapshot.</p>
     */
    @Select("""
            <script>
            SELECT id, chat_type, target_id, content, created_at, updated_at
            FROM semantic_memory
            WHERE chat_type = #{chatType} AND target_id = #{targetId} AND content = #{content}
            <if test="_databaseId == 'mysql'">FOR SHARE</if>
            </script>
            """)
    SemanticFact selectStored(SemanticFact fact);
}
