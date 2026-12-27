package com.zincoid.nullbot.api.ai.model;

import com.zincoid.nullbot.api.ai.tool.ToolCall;

import java.util.List;

/**
 * 模型响应：工具调用、正文、推理内容与 token 用量。
 * <p>Model response: tool calls, content, reasoning, and token usage.</p>
 *
 * @param toolCalls the tool calls, empty when the response has none
 * @param content   the text content, null when the response only calls tools
 * @param reasoning the reasoning content, nullable
 * @param usage     the token usage, nullable
 */
public record ModelResponse(
        List<ToolCall> toolCalls,
        String content,
        String reasoning,
        ModelUsage usage
) {

    public ModelResponse {
        toolCalls = toolCalls != null ? toolCalls : List.of();
    }

    public static ModelResponse text(String content, String reasoning, ModelUsage usage) {
        return new ModelResponse(List.of(), content, reasoning, usage);
    }

    public static ModelResponse tool(List<ToolCall> toolCalls, String reasoning, ModelUsage usage) {
        return new ModelResponse(toolCalls, null, reasoning, usage);
    }

    public ModelResponse withUsage(ModelUsage usage) {
        return new ModelResponse(toolCalls, content, reasoning, usage);
    }
}
