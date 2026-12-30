package com.zincoid.nullbot.core.platform.persistence.po;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.zincoid.nullbot.core.platform.persistence.enums.ChatType;
import com.zincoid.nullbot.core.platform.persistence.enums.MessageRole;
import com.zincoid.nullbot.core.platform.persistence.enums.MessageStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 保存会话消息的角色、内容、推理文本及压缩状态。
 * <p>Stores the role, content, reasoning and compaction state of a chat message.</p>
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
@TableName("message")
public class Message {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private ChatType chatType;
    private String targetId;
    private String externalId;
    private String senderId;
    private String senderName;
    private MessageRole role;
    private MessageStatus status;
    private String content;
    private String reasoning;
    private LocalDateTime createdAt;
}
