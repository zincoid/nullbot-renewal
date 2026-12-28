package com.zincoid.nullbot.core.bot.aichat.tool;

import com.zincoid.nullbot.api.ai.tool.Tool;
import com.zincoid.nullbot.api.ai.tool.ToolDefinition;
import com.zincoid.nullbot.api.ai.tool.ToolHost;
import com.zincoid.nullbot.api.ai.tool.ToolResult;
import com.zincoid.nullbot.api.util.JsonUtils;
import org.springframework.stereotype.Component;

/**
 * 消息撤回工具：按消息 ID 撤回当前会话中的消息。
 * <p>Message recall tool: recalls a message in the current chat by message id.</p>
 */
@Component
public class RecallTool implements Tool {

    @Override
    public ToolDefinition definition() {
        return ToolDefinition.builder("recall", """
                        Recalls a message in the current chat by message id.
                        Use the id from the [id=...] prefix in the message history.""")
                .addString("id", "message id", true)
                .build();
    }

    @Override
    public ToolResult run(ToolHost host, String json) {
        Args args = JsonUtils.parse(json, Args.class);
        if (args.id == null || args.id.isBlank()) {
            return ToolResult.error("Missing message id");
        }
        return host.recall(args.id);
    }

    private record Args(String id) {
    }
}
