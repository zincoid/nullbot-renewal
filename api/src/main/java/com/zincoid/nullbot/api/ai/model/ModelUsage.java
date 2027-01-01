package com.zincoid.nullbot.api.ai.model;

/**
 * 模型用量：输入与输出 token 数。
 * <p>Model usage: input and output token counts.</p>
 *
 * @param inputTokens  the input token count, nullable when the provider omits it
 * @param outputTokens the output token count, nullable when the provider omits it
 */
public record ModelUsage(Integer inputTokens, Integer outputTokens) {

    /**
     * 累加各轮用量，未上报的项保留已有计数。
     * <p>Adds reported token counts, leaving a count null if neither round reported it.</p>
     *
     * @param first  the accumulated usage, nullable
     * @param second the next round's usage, nullable
     * @return the combined usage, or null if both inputs are null
     */
    public static ModelUsage plus(ModelUsage first, ModelUsage second) {
        if (first == null) return second;
        if (second == null) return first;
        return new ModelUsage(
                sum(first.inputTokens, second.inputTokens),
                sum(first.outputTokens, second.outputTokens));
    }

    private static Integer sum(Integer first, Integer second) {
        if (first == null) return second;
        if (second == null) return first;
        return first + second;
    }
}
