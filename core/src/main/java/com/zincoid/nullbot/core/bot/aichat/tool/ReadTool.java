package com.zincoid.nullbot.core.bot.aichat.tool;

import com.zincoid.nullbot.api.ai.tool.Tool;
import com.zincoid.nullbot.api.ai.tool.ToolDefinition;
import com.zincoid.nullbot.api.ai.tool.ToolHost;
import com.zincoid.nullbot.api.ai.tool.ToolResult;
import com.zincoid.nullbot.api.util.JsonUtils;
import com.zincoid.nullbot.core.module.identity.UserLabels;
import com.zincoid.nullbot.core.module.message.AttachmentService;
import com.zincoid.nullbot.core.module.message.MessageService;
import com.zincoid.nullbot.core.platform.persistence.po.Attachment;
import com.zincoid.nullbot.core.platform.persistence.po.Message;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 消息查看工具：按消息 ID 返回正文与附件 ID。
 * <p>Message tool: returns a message's content and attachment ids.</p>
 */
@Component
@RequiredArgsConstructor
public class ReadTool implements Tool {

    private final MessageService messageService;
    private final AttachmentService attachmentService;

    @Override
    public ToolDefinition definition() {
        return ToolDefinition.builder("read", """
                        Returns a message's content and attachment ids.""")
                .addString("id", "message id", true)
                .build();
    }

    @Override
    public ToolResult run(ToolHost host, String json) {
        Args args = JsonUtils.parse(json, Args.class);
        Message msg = messageService.find(args.id);
        if (msg == null)
            return ToolResult.error("Message not found: " + args.id);
        String content = msg.getContent() == null
                ? "(No content)" : msg.getContent();
        StringBuilder text = new StringBuilder()
                .append("[id=").append(msg.getId()).append("] ")
                .append(UserLabels.of(msg.getNickname(), msg.getUserId())).append(": ")
                .append(content);
        List<Long> attachments = attachmentService.listByMessageId(msg.getId()).stream()
                .map(Attachment::getId)
                .toList();
        if (attachments.isEmpty()) text.append("\nAttachments: none");
        else text.append("\nAttachments: ").append(String.join(
                ", ", attachments.stream().map(String::valueOf).toList()));
        return ToolResult.success(text.toString());
    }

    private record Args(String id) {
    }
}
