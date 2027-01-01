package com.zincoid.nullbot.core.platform.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.zincoid.nullbot.core.platform.persistence.enums.ChatType;
import com.zincoid.nullbot.core.platform.persistence.po.Message;
import com.zincoid.nullbot.core.platform.persistence.row.MessageChatRow;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 按会话汇总消息并读取保留窗口之外的历史记录。
 * <p>Summarizes chat activity and reads messages outside the retention window.</p>
 */
@Mapper
public interface MessageMapper extends BaseMapper<Message> {

    /**
     * 用窗口内最旧消息的时间和 ID 作边界，从窗口外最旧的消息开始读取。
     * <p>Reads a bounded batch before the oldest retained message, using the id to break timestamp ties.</p>
     *
     * @param chatType the chat type
     * @param targetId the raw platform id of the group or user
     * @param offset   the zero-based offset of the last message to keep, newest first
     * @param limit    the maximum number of overflow rows
     * @return the ids and statuses of excess messages, oldest first
     */
    @Select("""
            SELECT `id`, `status` FROM `message`
            WHERE `chat_type` = #{chatType} AND `target_id` = #{targetId}
              AND (`created_at`, `id`) < (
                  SELECT `created_at`, `id` FROM `message`
                  WHERE `chat_type` = #{chatType} AND `target_id` = #{targetId}
                  ORDER BY `created_at` DESC, `id` DESC
                  LIMIT 1 OFFSET #{offset}
              )
            ORDER BY `created_at`, `id`
            LIMIT #{limit}
            """)
    List<Message> overflow(
            @Param("chatType") ChatType chatType, @Param("targetId") String targetId,
            @Param("offset") int offset, @Param("limit") int limit);

    /**
     * 按会话汇总保留的消息数与最后消息时间。
     * <p>Summarizes retained message counts and last message times per chat.</p>
     *
     * @return the chat summary rows, newest activity first
     */
    @Select("""
            SELECT `chat_type` AS `chatType`, `target_id` AS `targetId`,
                   COUNT(*) AS `messages`,
                   MAX(`created_at`) AS `lastAt`
            FROM `message`
            GROUP BY `chat_type`, `target_id`
            ORDER BY MAX(`created_at`) DESC, `chat_type`, `target_id` ASC
            """)
    List<MessageChatRow> chats();
}
