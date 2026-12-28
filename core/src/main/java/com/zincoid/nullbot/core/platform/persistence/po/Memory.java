package com.zincoid.nullbot.core.platform.persistence.po;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.zincoid.nullbot.core.platform.persistence.enums.MemoryType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 保存会话中一条情景记忆或语义记忆及其更新时间。
 * <p>Stores an episodic or semantic memory and its update time for a chat.</p>
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
@TableName("memory")
public class Memory {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private String chatId;
    private MemoryType type;
    private String content;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
