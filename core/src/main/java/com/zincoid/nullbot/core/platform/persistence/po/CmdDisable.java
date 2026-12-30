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
 * 会话内对整群或单个用户生效的指令禁用规则。
 * <p>Restricts a command for a whole group or a single user in a chat.</p>
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
@TableName("cmd_disable")
public class CmdDisable {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private ChatType chatType;
    private String targetId;
    private String userId;
    private String cmd;
    private LocalDateTime expiresAt;
}
