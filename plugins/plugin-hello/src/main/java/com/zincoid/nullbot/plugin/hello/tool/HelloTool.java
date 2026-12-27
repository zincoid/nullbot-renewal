package com.zincoid.nullbot.plugin.hello.tool;

import com.zincoid.nullbot.api.ai.tool.Tool;
import com.zincoid.nullbot.api.ai.tool.ToolDefinition;
import com.zincoid.nullbot.api.ai.tool.ToolHost;
import com.zincoid.nullbot.api.ai.tool.ToolResult;
import com.zincoid.nullbot.api.util.JsonUtils;

/**
 * 示例工具：通过 AI 工具调用返回问候。
 * <p>Sample tool: returns a greeting through an AI tool call.</p>
 */
public class HelloTool implements Tool {

    @Override
    public ToolDefinition definition() {
        return ToolDefinition.builder("hello", "Returns a greeting from the hello plugin.")
                .addString("text", "text to include in the greeting")
                .build();
    }

    @Override
    public ToolResult run(ToolHost host, String json) {
        Args args = json == null || json.isBlank()
                ? new Args(null)
                : JsonUtils.parse(json, Args.class);
        String text = args.text == null || args.text.isBlank()
                ? "Hello from the hello plugin."
                : "Hello, " + args.text + "!";
        return ToolResult.success(text);
    }

    private record Args(String text) {
    }
}
