package com.zincoid.nullbot.api.ai.message;

import com.zincoid.nullbot.api.exception.BotException;

/**
 * 工具结果消息。
 * <p>Tool result message.</p>
 *
 * @param toolCallId the tool call identifier, required
 * @param content    the tool result text
 */
public record ToolMsg(String toolCallId, String content) implements AiMsg {

    public ToolMsg {
        if (toolCallId == null || toolCallId.isBlank()) {
            throw BotException.invalid("Missing tool call id");
        }
    }
}
