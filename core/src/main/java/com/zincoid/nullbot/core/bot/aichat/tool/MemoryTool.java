package com.zincoid.nullbot.core.bot.aichat.tool;

import com.zincoid.nullbot.api.ai.tool.Tool;
import com.zincoid.nullbot.api.ai.tool.ToolDefinition;
import com.zincoid.nullbot.api.ai.tool.ToolHost;
import com.zincoid.nullbot.api.ai.tool.ToolResult;
import com.zincoid.nullbot.api.exception.BotException;
import com.zincoid.nullbot.api.util.JsonUtils;
import com.zincoid.nullbot.core.module.ai.memory.MemoryService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Set;

/**
 * 让模型维护当前会话的长期事实。
 * <p>Manages long-term facts in the current chat.</p>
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
                        Use "update" by id only for an explicit correction to the same subject and fact.
                        Ask for clarification if the subject or note is ambiguous in a shared chat.
                        Use "delete" to remove one note by id.
                        Use "search" to find notes by keyword; an empty keyword lists the latest notes.""")
                .addEnum("action", "operation", Set.of("add", "update", "delete", "search"), true)
                .addString("content", "full note for add or update, up to 512 UTF-16 code units")
                .addInteger("id", "note id for update or delete")
                .addString("keyword", "keyword for search; empty lists the latest notes")
                .addInteger("limit", "maximum number of results, default 16, up to 64")
                .build();
    }

    @Override
    public ToolResult run(ToolHost host, String json) {
        Args args = JsonUtils.parse(json, Args.class);
        if (args.action == null || args.action.isBlank()) {
            return ToolResult.error("Missing action");
        }
        String chatId = host.chatId();
        try {
            return switch (args.action) {
                case "add" -> ToolResult.success("Memory saved: id="
                        + memoryService.addSemantic(chatId, args.content).getId());
                case "update", "delete" -> {
                    if (args.id == null) yield ToolResult.error("Missing id");
                    boolean update = args.action.equals("update");
                    boolean found = update
                            ? memoryService.updateSemantic(chatId, args.id, args.content)
                            : memoryService.deleteSemantic(chatId, args.id);
                    if (!found) yield ToolResult.error("Memory not found: id=" + args.id);
                    yield ToolResult.success((update ? "Memory updated: id=" : "Memory deleted: id=") + args.id);
                }
                case "search" -> search(chatId, args);
                default -> ToolResult.error("Unsupported action: " + args.action);
            };
        } catch (BotException e) {
            return ToolResult.error(e.getMessage());
        }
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
