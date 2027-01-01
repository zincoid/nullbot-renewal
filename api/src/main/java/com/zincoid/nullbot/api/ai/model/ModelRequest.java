package com.zincoid.nullbot.api.ai.model;

import com.zincoid.nullbot.api.ai.message.AiMsg;
import com.zincoid.nullbot.api.ai.tool.ToolDefinition;
import com.zincoid.nullbot.api.model.Effort;

import java.util.List;

/**
 * 模型请求：消息列表、工具定义、推理强度与输出上限。
 * <p>Model request: messages, tool definitions, reasoning effort, and output limit.</p>
 *
 * @param messages  the messages of the request
 * @param tools     the tool definitions, empty when no tools are provided
 * @param effort    the reasoning effort, nullable
 * @param maxTokens the output token limit
 */
public record ModelRequest(
        List<AiMsg> messages,
        List<ToolDefinition> tools,
        Effort effort,
        int maxTokens
) {

    public ModelRequest {
        tools = tools != null ? tools : List.of();
    }

    /**
     * 构造带工具定义的模型请求。
     * <p>Creates a request with optional tools.</p>
     *
     * @param messages  the messages in model order
     * @param tools     the available tool definitions, or null to disable tools
     * @param effort    the reasoning effort, if specified
     * @param maxTokens the output token limit
     * @return the model request
     */
    public static ModelRequest of(
            List<AiMsg> messages, List<ToolDefinition> tools, Effort effort, int maxTokens) {
        return new ModelRequest(messages, tools, effort, maxTokens);
    }

    /**
     * 构造不带工具的模型请求。
     * <p>Creates a request without tools.</p>
     *
     * @param messages  the messages in model order
     * @param effort    the reasoning effort, if specified
     * @param maxTokens the output token limit
     * @return the model request
     */
    public static ModelRequest of(List<AiMsg> messages, Effort effort, int maxTokens) {
        return new ModelRequest(messages, null, effort, maxTokens);
    }
}
