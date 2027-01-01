package com.zincoid.nullbot.core.bot.aichat.tool;

import com.zincoid.nullbot.api.ai.tool.Tool;
import com.zincoid.nullbot.api.ai.tool.ToolDefinition;
import com.zincoid.nullbot.api.ai.tool.ToolHost;
import com.zincoid.nullbot.api.ai.tool.ToolResult;
import com.zincoid.nullbot.api.model.FileInfo;
import com.zincoid.nullbot.api.render.ImageData;
import com.zincoid.nullbot.api.util.JsonUtils;
import com.zincoid.nullbot.core.module.content.AttachmentService;
import com.zincoid.nullbot.core.module.content.FileService;
import com.zincoid.nullbot.core.module.content.MessageService;
import com.zincoid.nullbot.core.platform.persistence.po.Attachment;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.function.Supplier;

/**
 * 图片查看工具：按收藏文件 ID 或聊天附件 ID 读取图片并附给模型。
 * <p>Image tool: reads an image by collection file id or chat attachment id and attaches it to the model.</p>
 */
@Component
@RequiredArgsConstructor
public class ViewTool implements Tool {

    private static final long MAX_IMAGE_BYTES = 64L * 1024 * 1024;

    private final FileService fileService;
    private final AttachmentService attachmentService;
    private final MessageService messageService;

    @Override
    public ToolDefinition definition() {
        return ToolDefinition.builder("view", """
                        Attaches a stored image to the conversation so you can see it.
                        Use file for a collection file id from the search tool, or attachment for a chat\
                         attachment id from the read tool; provide exactly one.""")
                .addInteger("file", "collection file id from the search tool, optional")
                .addInteger("attachment", "chat attachment id from the read tool, optional")
                .build();
    }

    @Override
    public ToolResult run(ToolHost host, String json) {
        Args args = JsonUtils.parse(json, Args.class);
        boolean hasFile = args.file != null;
        boolean hasAttachment = args.attachment != null;
        if (hasFile == hasAttachment) {
            return ToolResult.error("Provide exactly one of file or attachment");
        }
        if (hasFile) {
            FileInfo file = fileService.find(args.file);
            if (file == null) return ToolResult.error("File not found: " + args.file);
            return attach(file.original(), file.size(),
                    () -> fileService.read(file));
        }
        Attachment attachment = attachmentService.find(args.attachment);
        if (attachment == null || messageService.findRecord(host.chatId(), attachment.getMessageId()) == null) {
            return ToolResult.error("Attachment not found: " + args.attachment);
        }
        return attach(attachment.getOriginal(), attachment.getSize(),
                () -> attachmentService.read(attachment));
    }

    /**
     * 校验大小并把图片转成 data URI 返回。
     * <p>Checks the size and returns the image as a data URI.</p>
     *
     * @param original the original filename
     * @param size     the file size in bytes, or null if unknown
     * @param reader   the supplier that reads the file bytes after the size check
     * @return the tool result with the image data URI
     */
    private static ToolResult attach(String original, Long size, Supplier<byte[]> reader) {
        if (size != null && size > MAX_IMAGE_BYTES) {
            return ToolResult.error("Image too large");
        }
        String data = ImageData.imageDataUri(reader.get());
        if (data.isBlank()) return ToolResult.error("Not an image: " + original);
        return ToolResult.success("Image attached: " + original, List.of(data));
    }

    private record Args(Long file, Long attachment) {
    }
}
