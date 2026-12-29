package com.zincoid.nullbot.core.platform.persistence.po;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.zincoid.nullbot.api.model.Access;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 保存用户身份、权限及私聊功能开关。
 * <p>Stores user identity, access level and private chat feature flags.</p>
 */
@Data
@NoArgsConstructor
@TableName("user_identity")
public class User {

    @TableId(value = "id", type = IdType.INPUT)
    private String id;
    private String name;
    private Access access;
    private Boolean privateCmdEnabled = false;
    private Boolean privateAiChatEnabled = false;

    public User(String id, String name) {
        this.id = id;
        this.name = name;
        this.access = Access.NORMAL;
    }
}
