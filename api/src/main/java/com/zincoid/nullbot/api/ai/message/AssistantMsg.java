package com.zincoid.nullbot.api.ai.message;

import com.zincoid.nullbot.api.ai.tool.ToolCall;

import java.util.List;

/**
 * 助手消息。
 * <p>Assistant message.</p>
 *
 * @param content   the message text, nullable when only tool calls are present
 * @param toolCalls the tool calls, never null
 * @param reasoning the reasoning content, nullable
 */
public record AssistantMsg(String content, List<ToolCall> toolCalls, String reasoning)
        implements AiMsg {

    public AssistantMsg {
        toolCalls = toolCalls == null ? List.of() : List.copyOf(toolCalls);
    }

    /**
     * 复制并附加推理内容。
     * <p>Returns a copy with the reasoning content attached.</p>
     *
     * @param reasoning the reasoning content, nullable
     * @return the assistant message copy
     */
    public AssistantMsg withReasoning(String reasoning) {
        return new AssistantMsg(content, toolCalls, reasoning);
    }
}
