package com.zincoid.nullbot.core.platform.persistence.po;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * 将群内关键词映射到指令和预设参数。
 * <p>Maps a group keyword to a command and preset arguments.</p>
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
@TableName(value = "group_keyword", autoResultMap = true)
public class GroupKeyword {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private String groupId;
    private String keyword;
    private String cmd;
    // 无参规则写入 []。仅切换启用状态时保持 null，让局部更新跳过该列。
    @TableField(typeHandler = JacksonTypeHandler.class)
    private List<String> args;
    private Boolean enabled;
}
