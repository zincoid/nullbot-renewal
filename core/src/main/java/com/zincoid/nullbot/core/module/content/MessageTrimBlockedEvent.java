package com.zincoid.nullbot.core.module.content;

/**
 * 窗口修剪因遇到未压缩的已读消息而停止的事件。
 * <p>Event raised when window trimming stops at an uncompacted read message.</p>
 *
 * @param chatId the composite chat id
 */
public record MessageTrimBlockedEvent(String chatId) {
}
