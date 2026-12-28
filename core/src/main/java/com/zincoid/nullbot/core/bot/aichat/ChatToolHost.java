package com.zincoid.nullbot.core.bot.aichat;

import com.zincoid.nullbot.api.ai.tool.ToolHost;
import com.zincoid.nullbot.api.ai.tool.ToolResult;
import com.zincoid.nullbot.spi.model.MsgContent;
import lombok.RequiredArgsConstructor;

/**
 * 向工具提供本轮会话操作，并记录是否已发出最终回复。
 * <p>Exposes actions for the current turn and tracks delivery of the final reply.</p>
 */
@RequiredArgsConstructor
final class ChatToolHost implements ToolHost {

    private final ChatTurn turn;
    private final ChatActions actions;

    private boolean finalSent;
    private String reasoning;

    @Override
    public String chatId() {
        return turn.chatId();
    }

    @Override
    public boolean finalSent() {
        return finalSent;
    }

    @Override
    public void reasoning(String reasoning) {
        this.reasoning = reasoning;
    }

    @Override
    public ToolResult send(MsgContent content, boolean last) {
        ToolResult result = actions.send(turn, content, reasoning);
        if (last && !result.error()) {
            finalSent = true;
        }
        return result;
    }

    @Override
    public ToolResult mute(String userId, int minutes) {
        return actions.mute(turn, userId, minutes);
    }

    @Override
    public ToolResult recall(String messageId) {
        return actions.recall(turn, messageId);
    }
}
