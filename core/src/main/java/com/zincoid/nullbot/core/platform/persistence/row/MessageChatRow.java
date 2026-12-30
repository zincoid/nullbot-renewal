package com.zincoid.nullbot.core.platform.persistence.row;

import com.zincoid.nullbot.core.platform.persistence.enums.ChatType;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 消息会话汇总查询行。
 * <p>Message chat summary query row.</p>
 */
@Data
public class MessageChatRow {

    private ChatType chatType;
    private String targetId;
    private Long messages;
    private LocalDateTime lastAt;
}
