package com.zincoid.nullbot.api.ai.tool;

/**
 * 模型可调用的工具。
 * <p>A tool callable by the model.
 */
public interface Tool {

    /**
     * 工具定义。
     * <p>Returns the tool definition.
     *
     * @return the tool definition
     */
    ToolDefinition definition();

    /**
     * 执行工具。
     * <p>Runs the tool.
     *
     * @param host the tool host
     * @param json the raw JSON arguments
     * @return the tool result
     */
    ToolResult run(ToolHost host, String json);
}
