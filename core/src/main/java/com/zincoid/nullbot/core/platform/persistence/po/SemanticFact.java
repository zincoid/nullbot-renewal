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
 * 保存会话中的一条长期事实。
 * <p>Stores one long-term fact for a chat.</p>
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
@TableName("semantic_memory")
public class SemanticFact {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private ChatType chatType;
    private String targetId;
    private String content;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
