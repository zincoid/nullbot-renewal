package com.zincoid.nullbot.core.bot.aichat.tool;

import com.zincoid.nullbot.api.ai.tool.Tool;
import com.zincoid.nullbot.api.ai.tool.ToolDefinition;
import com.zincoid.nullbot.api.ai.tool.ToolHost;
import com.zincoid.nullbot.api.ai.tool.ToolResult;
import com.zincoid.nullbot.api.util.JsonUtils;
import org.springframework.stereotype.Component;

/**
 * 禁言工具：对当前群成员执行禁言或解除禁言。
 * <p>Mute tool: mutes or unmutes a member of the current group.</p>
 */
@Component
public class MuteTool implements Tool {

    @Override
    public ToolDefinition definition() {
        return ToolDefinition.builder("mute", """
                        Mutes a member of the current group chat.
                        Use 0 minutes to unmute.""")
                .addString("user", "target user id", true)
                .addInteger("minutes", "duration in minutes, 0 to unmute", true)
                .build();
    }

    @Override
    public ToolResult run(ToolHost host, String json) {
        Args args = JsonUtils.parse(json, Args.class);
        if (args.user == null || args.user.isBlank())
            return ToolResult.error("Missing user");
        if (args.minutes == null)
            return ToolResult.error("Missing minutes");
        return host.mute(args.user, args.minutes);
    }

    private record Args(String user, Integer minutes) {
    }
}
