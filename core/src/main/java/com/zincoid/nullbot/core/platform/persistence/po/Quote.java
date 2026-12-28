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
 * 记录收藏的原文、发言人和时间。
 * <p>Stores a saved quote with the speaker and timestamp.</p>
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
@TableName("`quote`")
public class Quote {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private LocalDateTime time;
    private String userId;
    private String nickname;
    private String text;
}
