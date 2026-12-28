package com.zincoid.nullbot.api.cmd;

import com.zincoid.nullbot.api.i18n.LocalizedText;
import com.zincoid.nullbot.api.input.InputMode;
import com.zincoid.nullbot.api.input.InputOperations;
import com.zincoid.nullbot.api.input.InputResult;
import com.zincoid.nullbot.api.model.Language;
import com.zincoid.nullbot.spi.event.GroupEvent;
import com.zincoid.nullbot.spi.event.MsgEvent;
import com.zincoid.nullbot.spi.model.MsgContent;
import com.zincoid.nullbot.spi.port.BotClient;

import java.util.List;

/**
 * 指令执行上下文，提供当前会话的消息发送与输入等待。
 * <p>Command execution context for sending messages and waiting for replies in the current chat.</p>
 *
 * @param client      the outbound port
 * @param inputs      the input operations provided by the host
 * @param event       the triggering message event
 * @param cmd         the bound command
 * @param params      the raw command parameters
 * @param language    the resolved reply language
 * @param checkAccess whether to run access checks
 */
public record CmdContext(
        BotClient client,
        InputOperations inputs,
        MsgEvent event,
        Cmd cmd,
        List<String> params,
        Language language,
        boolean checkAccess
) {

    public CmdContext {
        params = List.copyOf(params);
        language = language == null ? Language.ZH : language;
    }

    // ════ Send ════════════════════

    /**
     * 以纯文本发送到指令来源会话。
     * <p>Sends plain text to the chat the command came from.</p>
     *
     * @param template the text template
     * @param args     the format arguments
     */
    public void send(LocalizedText template, Object... args) {
        send(text(template, args));
    }

    /**
     * 以纯文本发送到指令来源会话。
     * <p>Sends plain text to the chat the command came from.</p>
     *
     * @param text the message text
     */
    public void send(String text) {
        send(MsgContent.of(text));
    }

    /**
     * 以消息内容发送到指令来源会话。
     * <p>Sends message content to the chat the command came from.</p>
     *
     * @param content the message content
     */
    public void send(MsgContent content) {
        if (event instanceof GroupEvent group) {
            client.sendGroupMsg(group.groupId(), content);
        } else {
            client.sendPrivateMsg(event.userId(), content);
        }
    }

    // ════ Input ═══════════════════

    /**
     * 在指令来源会话中等待匹配的回复。
     * <p>Waits for matching replies in the chat the command came from.</p>
     *
     * @param mode    the wait mode
     * @param pattern the regular expression matching the entire message
     * @param timeout the timeout in seconds
     * @return the matched inputs, empty if none arrived
     */
    public List<InputResult> input(InputMode mode, String pattern, long timeout) {
        return input(mode, pattern, timeout, false);
    }

    /**
     * 在指令来源会话中等待回复，可允许后续等待覆盖本次等待。
     * <p>Waits for replies in the current chat and optionally allows a later wait to replace this one.</p>
     *
     * @param mode        the wait mode
     * @param pattern     the regular expression matching the entire message
     * @param timeout     the timeout in seconds
     * @param replaceable whether a later wait may replace this one
     * @return the matched inputs, empty if none arrived
     */
    public List<InputResult> input(InputMode mode, String pattern, long timeout, boolean replaceable) {
        return inputs.request(mode, event, pattern, timeout, replaceable);
    }

    /**
     * 检查当前会话中指定模式的等待是否仍在进行。
     * <p>Checks for a pending wait in the current chat.</p>
     *
     * @param mode the wait mode
     * @return true if a wait is pending
     */
    public boolean isInputting(InputMode mode) {
        return inputs.isWaiting(mode, event);
    }

    /**
     * 取消当前会话中指定模式的等待。
     * <p>Cancels the matching wait in the current chat.</p>
     *
     * @param mode the wait mode
     */
    public void cancelInput(InputMode mode) {
        inputs.cancelWait(mode, event);
    }

    // ════ Text ════════════════════

    /**
     * 按当前语言获取文案并填入参数。
     * <p>Returns the localized text with the supplied arguments.</p>
     *
     * @param template the text template
     * @param args     the format arguments
     * @return the localized text
     */
    public String text(LocalizedText template, Object... args) {
        return template.of(language, args);
    }

    /**
     * 构造使用当前语言文案的告警异常。
     * <p>Builds a warning exception with text in the current language.</p>
     *
     * @param template the text template
     * @param args     the format arguments
     * @return the warning exception
     */
    public CmdException warn(LocalizedText template, Object... args) {
        return CmdException.warn(text(template, args));
    }

    /**
     * 构造使用当前语言文案的提示异常。
     * <p>Builds an info exception with text in the current language.</p>
     *
     * @param template the text template
     * @param args     the format arguments
     * @return the info exception
     */
    public CmdException info(LocalizedText template, Object... args) {
        return CmdException.info(text(template, args));
    }
}
