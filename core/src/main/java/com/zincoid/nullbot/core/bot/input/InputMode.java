package com.zincoid.nullbot.core.bot.input;

/**
 * 输入等待模式：PS 等待当前会话中的指定用户，GS 和 GM 接受群内任意成员的输入。
 * <p>PS targets one user in a chat. GS and GM accept input from any group member.</p>
 */
public enum InputMode {

    /**
     * 等待指定用户在原群或原私聊中的一次回复。
     * <p>One reply from the specified user in the original group or private chat.</p>
     */
    PS,

    /**
     * 等待群内首条匹配的回复。
     * <p>The first matching reply in the group.</p>
     */
    GS,

    /**
     * 收集群内多条匹配的回复。
     * <p>Multiple matching replies in the group.</p>
     */
    GM
}
