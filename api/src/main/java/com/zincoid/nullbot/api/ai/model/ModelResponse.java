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

    /**
     * 构造不请求工具的文本回复。
     * <p>Creates a text response with no tool calls.</p>
     *
     * @param content   the reply text
     * @param reasoning the reasoning text, if available
     * @param usage     the token counts, if available
     * @return the text response
     */
    public static ModelResponse text(String content, String reasoning, ModelUsage usage) {
        return new ModelResponse(List.of(), content, reasoning, usage);
    }

    /**
     * 构造工具调用请求，保留模型给出的顺序。
     * <p>Preserves the order of tool calls requested by the model.</p>
     *
     * @param toolCalls the tool calls in execution order
     * @param reasoning the reasoning text, if available
     * @param usage     the token counts, if available
     * @return a tool response without reply text
     */
    public static ModelResponse tool(List<ToolCall> toolCalls, String reasoning, ModelUsage usage) {
        return new ModelResponse(toolCalls, null, reasoning, usage);
    }

    /**
     * 用指定的用量替换本轮统计，保留回复内容。
     * <p>Copies this response with replacement token counts.</p>
     *
     * @param usage the replacement token counts, or null if unknown
     * @return the updated response
     */
    public ModelResponse withUsage(ModelUsage usage) {
        return new ModelResponse(toolCalls, content, reasoning, usage);
    }
}
