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

    /**
     * 返回纯文本工具结果。
     * <p>Reports successful execution with text only.</p>
     *
     * @param text the text for the model
     * @return a successful result
     */
    public static ToolResult success(String text) {
        return new ToolResult(text, List.of(), false);
    }

    /**
     * 返回文本和图像，缺失的图像列表视为空。
     * <p>Returns text and optional images to the model.</p>
     *
     * @param text   the result text
     * @param images the image inputs, or null for none
     * @return a successful result
     */
    public static ToolResult success(String text, List<String> images) {
        return new ToolResult(text, images != null ? images : List.of(), false);
    }

    /**
     * 将失败原因交给模型。
     * <p>Reports a tool failure to the model.</p>
     *
     * @param text the failure details
     * @return an error result without images
     */
    public static ToolResult error(String text) {
        return new ToolResult(text, List.of(), true);
    }
}
