package com.zincoid.nullbot.core.platform.persistence.po;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.zincoid.nullbot.core.platform.persistence.enums.ChatType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 保存一个会话的滚动摘要。
 * <p>Stores the rolling summary for a chat.</p>
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
@TableName("episodic_memory")
public class EpisodicSummary {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private ChatType chatType;
    private String targetId;
    private String content;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
