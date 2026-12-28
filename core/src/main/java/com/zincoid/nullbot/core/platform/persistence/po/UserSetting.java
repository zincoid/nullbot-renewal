package com.zincoid.nullbot.core.platform.persistence.po;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.zincoid.nullbot.api.model.Effort;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 保存用户在私聊中的 AI 提示词、推理强度与记忆开关。
 * <p>Stores a user's private chat prompt, reasoning effort and memory preferences.</p>
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
@TableName("user_setting")
public class UserSetting {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private String userId;
    private String privateAiPrompt;
    private Effort privateAiEffort;
    private Boolean privateAiInjectionGuardEnabled;
    private Boolean privateAiEpisodicMemoryEnabled;
    private Boolean privateAiSemanticMemoryEnabled;
}
