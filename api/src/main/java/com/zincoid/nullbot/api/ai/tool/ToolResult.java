package com.zincoid.nullbot.api.ai.tool;

import java.util.List;

/**
 * 工具执行结果：文本、图片与错误标记。
 * <p>Tool result: text, images, and error flag.</p>
 *
 * @param text   the result text
 * @param images the images to feed back to the model
 * @param error  whether the result is an error
 */
public record ToolResult(String text, List<String> images, boolean error) {

    public static ToolResult success(String text) {
        return new ToolResult(text, List.of(), false);
    }

    public static ToolResult success(String text, List<String> images) {
        return new ToolResult(text, images != null ? images : List.of(), false);
    }

    public static ToolResult error(String text) {
        return new ToolResult(text, List.of(), true);
    }
}
