package com.zincoid.nullbot.core.platform.persistence.po;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 以配置键保存全局设置及其说明。
 * <p>Stores each global setting and its description by key.</p>
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
@TableName("config")
public class Config {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    @TableField("`key`")
    private String key;
    private String value;
    private String description;
    private LocalDateTime updatedAt;
}
