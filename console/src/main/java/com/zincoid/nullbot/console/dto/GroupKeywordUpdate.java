package com.zincoid.nullbot.console.dto;

import com.zincoid.nullbot.api.cmd.Cmd;
import com.zincoid.nullbot.core.module.rule.GroupKeywordService;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * 群关键词规则更新请求。
 * <p>Request to update a group keyword rule.</p>
 *
 * @param keyword the keyword to match
 * @param cmd     the command name to dispatch
 * @param args    the command arguments, nullable
 */
public record GroupKeywordUpdate(
        @NotBlank(message = "Keyword is required")
        @Size(max = GroupKeywordService.MAX_KEYWORD_LENGTH, message = "Keyword must not exceed {max} characters")
        String keyword,

        @NotBlank(message = "Command is required")
        @Size(max = Cmd.MAX_NAME_LENGTH, message = "Command must not exceed {max} characters")
        String cmd,

        @Size(max = 50, message = "Too many arguments")
        List<@NotBlank(message = "Argument must not be blank")
                @Size(max = 255, message = "Argument must not exceed 255 characters") String> args
) {
}
