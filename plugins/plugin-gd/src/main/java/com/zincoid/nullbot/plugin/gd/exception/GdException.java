package com.zincoid.nullbot.plugin.gd.exception;

/**
 * GD 插件的网络请求、数据解析或本地存储失败。
 * <p>Signals a network, parsing, or storage failure in the GD plugin.</p>
 */
public class GdException extends RuntimeException {

    public GdException(String message) {
        super(message);
    }

    public GdException(String message, Throwable cause) {
        super(message, cause);
    }
}
