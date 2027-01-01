package com.zincoid.nullbot.core.module.ai.agent;

import com.zincoid.nullbot.api.exception.BotException;
import com.zincoid.nullbot.api.model.Effort;

/**
 * 单次对话的调用参数：推理强度、输出上限、工具轮数上限与记忆开关。
 * <p>Per-conversation invocation options: reasoning effort, output limit, tool round limit, and memory switches.</p>
 *
 * @param effort                the reasoning effort
 * @param maxTokens             the maximum number of output tokens
 * @param maxToolCalls          the maximum number of tool call rounds
 * @param episodicMemoryEnabled whether the episodic summary is injected
 * @param semanticMemoryEnabled whether semantic facts are injected and the memory tool is available
 */
public record ChatOptions(
        Effort effort, int maxTokens, int maxToolCalls,
        boolean episodicMemoryEnabled, boolean semanticMemoryEnabled) {

    public ChatOptions {
        if (effort == null) throw BotException.invalid("Missing key: effort");
        if (maxTokens <= 0) throw BotException.invalid("Malformed value: " + maxTokens);
        if (maxToolCalls < 0) throw BotException.invalid("Malformed value: " + maxToolCalls);
    }
}
