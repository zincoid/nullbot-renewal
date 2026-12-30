package com.zincoid.nullbot.core.platform.persistence.po;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 保存语录原文、原发言人的署名和收录时间。
 * <p>Stores the original quote, its attribution and the collection time.</p>
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
@TableName("`quote`")
public class Quote {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private String authorId;
    private String authorName;
    private String text;
    private LocalDateTime createdAt;
}
