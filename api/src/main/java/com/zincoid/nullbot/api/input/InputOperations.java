package com.zincoid.nullbot.api.input;

import com.zincoid.nullbot.api.exception.BotException;
import com.zincoid.nullbot.spi.event.MsgEvent;

import java.util.List;

/**
 * 指令可用的输入等待操作，消息匹配与投递由宿主管理。
 * <p>Command input operations. The host matches and delivers incoming messages.</p>
 */
public interface InputOperations {

    /**
     * 等待完整匹配正则表达式的回复，超时或取消时返回已收集的输入。
     * <p>Waits for full matches and returns collected replies on timeout or cancellation.</p>
     *
     * @param mode        the wait mode
     * @param event       the initiating message
     * @param pattern     the regular expression
     * @param timeout     the timeout in seconds
     * @param replaceable whether a later wait may replace this one
     * @return the matched replies in arrival order
     * @throws BotException if another wait blocks registration or this thread is interrupted
     */
    List<InputResult> request(InputMode mode, MsgEvent event, String pattern, long timeout, boolean replaceable);

    /**
     * 检查指定会话和模式是否有正在进行的等待。
     * <p>Checks for a pending wait in the specified chat and mode.</p>
     *
     * @param mode  the wait mode
     * @param event the message identifying the chat and sender
     * @return true if a wait is pending
     */
    boolean isWaiting(InputMode mode, MsgEvent event);

    /**
     * 结束匹配的等待，保留已收集的回复。
     * <p>Ends the matching wait and preserves replies already collected.</p>
     *
     * @param mode  the wait mode
     * @param event the message identifying the chat and sender
     */
    void cancelWait(InputMode mode, MsgEvent event);
}
