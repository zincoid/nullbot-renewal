package com.zincoid.nullbot.core.bot.aichat.tool;

import com.zincoid.nullbot.api.ai.tool.Tool;
import com.zincoid.nullbot.api.ai.tool.ToolDefinition;
import com.zincoid.nullbot.api.ai.tool.ToolHost;
import com.zincoid.nullbot.api.ai.tool.ToolResult;
import com.zincoid.nullbot.api.util.JsonUtils;
import com.zincoid.nullbot.core.module.ai.memory.MemoryService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Set;

/**
 * 记忆工具：让模型新增、删除与搜索当前会话的长期事实。
 * <p>Memory tool: lets the model add, delete, and search long-term facts of the current chat.</p>
 */
@Component
@RequiredArgsConstructor
public class MemoryTool implements Tool {

    private static final int DEFAULT_LIMIT = 16;

    private final MemoryService memoryService;

    // ════ Tool ════════════════════

    @Override
    public ToolDefinition definition() {
        return ToolDefinition.builder("memory", """
                        Manages long-term notes of the current chat.
                        Use "add" only for durable facts or preferences the user explicitly stated.
                        Use "delete" to remove one note by id.
                        Use "search" to find notes by keyword; an empty keyword lists the latest notes.""")
                .addEnum("action", "operation", Set.of("add", "delete", "search"), true)
                .addString("content", "note content for add")
                .addInteger("id", "note id for delete")
                .addString("keyword", "keyword for search; empty lists the latest notes")
                .addInteger("limit", "maximum number of results")
                .build();
    }

    @Override
    public ToolResult run(ToolHost host, String json) {
        Args args = JsonUtils.parse(json, Args.class);
        if (args.action == null || args.action.isBlank()) {
            return ToolResult.error("Missing action");
        }
        String chatId = host.chatId();
        return switch (args.action) {
            case "add" -> add(chatId, args);
            case "delete" -> delete(chatId, args);
            case "search" -> search(chatId, args);
            default -> ToolResult.error("Unsupported action: " + args.action);
        };
    }

    // ════ Actions ═════════════════

    private ToolResult add(String chatId, Args args) {
        if (args.content == null || args.content.isBlank()) {
            return ToolResult.error("Missing content");
        }
        return ToolResult.success("Memory saved: id="
                + memoryService.addSemantic(chatId, args.content).getId());
    }

    private ToolResult delete(String chatId, Args args) {
        if (args.id == null) return ToolResult.error("Missing id");
        return memoryService.deleteSemantic(chatId, args.id)
                ? ToolResult.success("Memory deleted: id=" + args.id)
                : ToolResult.error("Memory not found: id=" + args.id);
    }

    private ToolResult search(String chatId, Args args) {
        int limit = args.limit == null ? DEFAULT_LIMIT : args.limit;
        StringBuilder text = new StringBuilder();
        memoryService.searchSemantic(chatId, args.keyword, limit).forEach(memory -> {
            if (!text.isEmpty()) {
                text.append('\n');
            }
            text.append("id=").append(memory.getId())
                    .append(": ").append(memory.getContent());
        });
        return ToolResult.success(text.isEmpty()
                ? "No memories found" : text.toString());
    }

    private record Args(String action, String content, Long id, String keyword, Integer limit) {
    }
}
