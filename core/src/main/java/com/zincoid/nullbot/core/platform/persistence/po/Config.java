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
 * 按配置键保存原始值和最后更新时间。
 * <p>Stores the raw value and last update time of each setting by key.</p>
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
@TableName("config")
public class Config {

    @TableId(value = "`key`", type = IdType.INPUT)
    private String key;
    private String value;
    private LocalDateTime updatedAt;
}
