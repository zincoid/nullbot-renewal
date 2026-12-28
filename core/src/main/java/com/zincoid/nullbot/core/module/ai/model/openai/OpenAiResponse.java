package com.zincoid.nullbot.core.module.ai.model.openai;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.zincoid.nullbot.api.ai.model.ModelResponse;
import com.zincoid.nullbot.api.ai.model.ModelUsage;
import com.zincoid.nullbot.api.ai.tool.ToolCall;
import com.zincoid.nullbot.api.exception.BotException;

import java.util.List;

/**
 * OpenAI 兼容的 Chat Completions 响应体。
 * <p>OpenAI-compatible Chat Completions response body.</p>
 *
 * @param choices the response choices
 * @param usage   the token usage, nullable when omitted by the provider
 */
public record OpenAiResponse(List<Choice> choices, Usage usage) {

    /**
     * 从首个候选项提取最终文本或工具调用，并保留用量信息。
     * <p>Extracts text or tool calls from the first choice and retains any reported token usage.</p>
     *
     * @return the mapped model response
     * @throws BotException if the message is missing or contains only reasoning
     */
    public ModelResponse toModelResponse() {
        Message message = choices == null || choices.isEmpty()
                ? null
                : choices.getFirst().message();
        if (message == null) throw BotException.external("AI no message");
        ModelUsage tokens = usage == null
                ? null
                : new ModelUsage(usage.promptTokens(), usage.completionTokens());
        String content = message.content() == null ? "" : message.content();
        String reasoning = message.reasoning() == null ? "" : message.reasoning();
        List<ToolCallNode> toolCallNodes = message.toolCallNodes();
        if (toolCallNodes == null || toolCallNodes.isEmpty()) {
            if (content.isBlank() && !reasoning.isBlank()) {
                throw BotException.external("AI reasoning truncated");
            }
            return ModelResponse.text(content, reasoning, tokens);
        }
        List<ToolCall> toolCalls = toolCallNodes.stream()
                .map(node -> new ToolCall(
                        node.id(),
                        node.function().name(),
                        node.function().arguments()))
                .toList();
        return ModelResponse.tool(toolCalls, reasoning, tokens);
    }

    public record Choice(Message message) {}

    public record Message(
            String content,
            @JsonProperty("reasoning_content") String reasoning,
            @JsonProperty("tool_calls") List<ToolCallNode> toolCallNodes) {}

    public record ToolCallNode(String id, Function function) {}

    public record Function(String name, String arguments) {}

    public record Usage(
            @JsonProperty("prompt_tokens") Integer promptTokens,
            @JsonProperty("completion_tokens") Integer completionTokens) {}
}
