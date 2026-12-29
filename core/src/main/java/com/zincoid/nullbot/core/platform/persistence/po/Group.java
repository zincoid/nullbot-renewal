package com.zincoid.nullbot.core.platform.persistence.po;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.zincoid.nullbot.api.model.Access;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 保存群身份、权限及群内功能开关。
 * <p>Stores group identity, access level and feature flags.</p>
 */
@Data
@NoArgsConstructor
@TableName("group_identity")
public class Group {

    @TableId(value = "id", type = IdType.INPUT)
    private String id;
    private String name;
    private Access access;
    private Boolean cmdEnabled = false;
    private Boolean aiChatEnabled = false;

    public Group(String id, String name) {
        this.id = id;
        this.name = name;
        this.access = Access.NORMAL;
    }
}
