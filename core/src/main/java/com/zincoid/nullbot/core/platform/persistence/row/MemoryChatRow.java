package com.zincoid.nullbot.core.platform.persistence.row;

import com.zincoid.nullbot.core.platform.persistence.enums.ChatType;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 记忆会话汇总查询行。
 * <p>Memory chat summary query row.</p>
 */
@Data
public class MemoryChatRow {

    private ChatType chatType;
    private String targetId;
    private Long episodic;
    private Long semantic;
    private LocalDateTime lastAt;
}
