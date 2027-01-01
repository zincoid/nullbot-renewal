package com.zincoid.nullbot.console.dto;

import com.zincoid.nullbot.api.cmd.Cmd;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 群聊指令禁用规则创建请求。
 * <p>Request to create a group command-disable rule.</p>
 *
 * @param userId   the target user id, or {@code *} for the whole group
 * @param cmd      the command name
 * @param duration the duration such as {@code 30m}, or null for a permanent rule
 */
public record GroupCmdDisableCreate(
        @NotBlank(message = "User is required")
        @Size(max = 64, message = "User must not exceed 64 characters")
        String userId,

        @NotBlank(message = "Command is required")
        @Size(max = Cmd.MAX_NAME_LENGTH, message = "Command must not exceed {max} characters")
        String cmd,

        @Size(max = 20, message = "Duration must not exceed 20 characters")
        String duration
) {
}
