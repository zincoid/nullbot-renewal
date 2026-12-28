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
    @TableField(typeHandler = JacksonTypeHandler.class)
    private List<String> args;
    private Boolean enabled;
}
