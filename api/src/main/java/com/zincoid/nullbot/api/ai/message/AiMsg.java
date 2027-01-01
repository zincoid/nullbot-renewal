package com.zincoid.nullbot.api.ai.message;

import com.zincoid.nullbot.api.ai.tool.ToolCall;

import java.util.List;

/**
 * 模型对话中的系统、用户、助手或工具消息。
 * <p>A system, user, assistant, or tool message in a model conversation.</p>
 */
public sealed interface AiMsg permits
        SystemMsg,
        UserMsg,
        AssistantMsg,
        ToolMsg {

    /**
     * 创建系统消息。
     * <p>Creates a system message.</p>
     *
     * @param content the system prompt
     * @return the system message
     */
    static AiMsg system(String content) {
        return new SystemMsg(content);
    }

    /**
     * 创建用户消息。
     * <p>Creates a user message.</p>
     *
     * @param content the message text
     * @return the user message
     */
    static AiMsg user(String content) {
        return user(null, content, null);
    }

    /**
     * 创建带名称与图片的用户消息。
     * <p>Creates a user message with a name and images.</p>
     *
     * @param name    the sender's name, nullable
     * @param content the message text
     * @param images  the image URLs, nullable
     * @return the user message
     */
    static AiMsg user(String name, String content, List<String> images) {
        return new UserMsg(name, content, images);
    }

    /**
     * 创建助手文本消息。
     * <p>Creates an assistant message with text content.</p>
     *
     * @param content the message text
     * @return the assistant message
     */
    static AssistantMsg assistant(String content) {
        return new AssistantMsg(content, null, null);
    }

    /**
     * 创建助手工具调用消息。
     * <p>Creates an assistant message with tool calls.</p>
     *
     * @param toolCalls the tool calls
     * @return the assistant message
     */
    static AssistantMsg assistant(List<ToolCall> toolCalls) {
        return new AssistantMsg(null, toolCalls, null);
    }

    /**
     * 创建工具结果消息。
     * <p>Creates a tool result message.</p>
     *
     * @param toolCallId the tool call identifier
     * @param content    the tool result text
     * @return the tool message
     */
    static AiMsg tool(String toolCallId, String content) {
        return new ToolMsg(toolCallId, content);
    }
}
