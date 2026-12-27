package com.zincoid.nullbot.core.module.ai.agent;

import com.zincoid.nullbot.api.ai.model.ModelResponse;
import com.zincoid.nullbot.api.ai.model.ModelUsage;
import com.zincoid.nullbot.api.exception.BotException;

/**
 * 单次对话的回复、累计用量和发送状态。
 * <p>Reply, cumulative usage and delivery status for a chat turn.</p>
 *
 * @param content   the final content, null when the final message was already sent
 * @param reasoning the reasoning content, nullable
 * @param usage     the token usage, nullable
 * @param finalSent whether the final message was already sent
 */
public record ChatResult(String content, String reasoning, ModelUsage usage, boolean finalSent) {

    public ChatResult {
        if (!finalSent && (content == null || content.isBlank())) {
            throw BotException.external("Empty AI response");
        }
    }

    static ChatResult reply(ModelResponse response, ModelUsage usage) {
        return new ChatResult(response.content(), response.reasoning(), usage, false);
    }

    static ChatResult sent(ModelUsage usage) {
        return new ChatResult(null, null, usage, true);
    }
}
