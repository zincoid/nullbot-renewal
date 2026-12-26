package com.zincoid.nullbot.core.module.ai.tool;

import com.zincoid.nullbot.core.platform.exception.BotException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 工具注册表：按名称索引内置与插件工具。
 * <p>Tool registry: indexes built-in and plugin tools by name.</p>
 */
@Slf4j
@Component
public class ToolRegistry {

    private static final Pattern NAME_PATTERN = Pattern.compile("[A-Za-z0-9_-]{1,64}");

    private volatile Snapshot snapshot = new Snapshot(Map.of());

    public ToolRegistry(List<Tool> tools) {
        if (!register(tools))
            throw BotException.internal("Built-in tool registration failed");
    }

    // ════ Get ═════════════════════

    /**
     * 按名称查找工具。
     * <p>Looks up a tool by name.</p>
     *
     * @param name the tool name
     * @return the tool, or null when unknown
     */
    public Tool get(String name) {
        Entry entry = name == null ? null : snapshot.entries().get(name);
        return entry == null ? null : entry.tool();
    }

    /**
     * 返回当前注册快照中按名称排序的工具定义。
     * <p>Returns the tool definitions in the current snapshot, sorted by name.</p>
     *
     * @return the registered tool definitions
     */
    public List<ToolDefinition> getDefinitions() {
        return snapshot.definitions();
    }

    // ════ Register ════════════════

    /**
     * 原子注册一组工具，任一名称非法或冲突时整组不注册。
     * <p>Registers a group of tools atomically; the whole group is rejected when any name is invalid or conflicts.</p>
     *
     * @param tools the tools to register
     * @return true when all tools were registered
     */
    public boolean register(Collection<Tool> tools) {
        return registerWithNames(tools).isPresent();
    }

    /**
     * 注册工具并返回声明顺序下的名称，避免宿主为展示状态再次读取插件定义。
     * <p>Registers tools and returns their names in declaration order without re-reading definitions.</p>
     *
     * @param tools the tools to register
     * @return the registered names, or an empty optional if the batch is invalid or conflicts
     */
    public synchronized Optional<List<String>> registerWithNames(Collection<Tool> tools) {
        if (tools == null || tools.isEmpty()) return Optional.of(List.of());
        Map<String, Entry> next = new LinkedHashMap<>(snapshot.entries());
        List<String> names = new ArrayList<>();
        for (Tool tool : tools) {
            if (tool == null) return Optional.empty();
            ToolDefinition definition = tool.definition();
            if (definition == null) return Optional.empty();
            String name = definition.name();
            if (name == null || !NAME_PATTERN.matcher(name).matches()) {
                log.warn("Invalid tool name: {} ({})", name, tool.getClass().getSimpleName());
                return Optional.empty();
            }
            Entry registered = next.put(name, new Entry(tool, definition));
            if (registered != null && registered.tool() != tool) {
                log.warn("Tool name conflict: {} ({})", name, tool.getClass().getSimpleName());
                return Optional.empty();
            }
            names.add(name);
        }
        snapshot = new Snapshot(next);
        return Optional.of(List.copyOf(names));
    }

    /**
     * 按工具实例反注册其全部名称。
     * <p>Unregisters every name mapped to the given tool instances.</p>
     *
     * @param tools the tool instances to remove
     */
    public synchronized void unregister(Collection<Tool> tools) {
        if (tools == null || tools.isEmpty()) return;
        Set<Tool> targets = Collections.newSetFromMap(new IdentityHashMap<>());
        targets.addAll(tools);
        Map<String, Entry> next = new LinkedHashMap<>(snapshot.entries());
        if (next.values().removeIf(entry -> targets.contains(entry.tool()))) snapshot = new Snapshot(next);
    }

    private record Snapshot(Map<String, Entry> entries, List<ToolDefinition> definitions) {

        Snapshot(Map<String, Entry> entries) {
            this(Map.copyOf(entries), entries.values().stream()
                    .map(Entry::definition)
                    .sorted(Comparator.comparing(ToolDefinition::name))
                    .toList());
        }
    }

    private record Entry(Tool tool, ToolDefinition definition) {
    }
}
