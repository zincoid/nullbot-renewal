package com.zincoid.nullbot.core.module.ai.tool;

import com.zincoid.nullbot.api.ai.tool.Tool;
import com.zincoid.nullbot.api.ai.tool.ToolDefinition;
import com.zincoid.nullbot.api.exception.BotException;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 按名称查找内置与插件工具，读操作共享同一份已发布快照。
 * <p>Indexes built-in and plugin tools by name and publishes a snapshot for readers.</p>
 */
@Component
public class ToolRegistry {

    private static final Pattern NAME_PATTERN = Pattern.compile("[A-Za-z0-9_-]{1,64}");

    private volatile Snapshot snapshot = new Snapshot(Map.of());

    public ToolRegistry(List<Tool> tools) {
        register(tools);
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
     * 按声明顺序注册工具，定义无效或重名时整批拒绝。
     * <p>Registers tools in declaration order and rejects the batch on invalid or duplicate definitions.</p>
     *
     * @param tools the tools to register
     * @return the registered names in declaration order
     * @throws BotException if a definition is invalid or a name conflicts
     */
    public synchronized List<String> register(Collection<Tool> tools) {
        if (tools == null || tools.isEmpty()) return List.of();
        Map<String, Entry> next = new LinkedHashMap<>(snapshot.entries());
        Set<String> names = new LinkedHashSet<>();
        for (Tool tool : tools) {
            if (tool == null) throw BotException.invalid("Tool must not be null");
            ToolDefinition definition = tool.definition();
            if (definition == null) {
                throw BotException.invalid("Missing tool definition: " + tool.getClass().getSimpleName());
            }
            String name = definition.name();
            if (name == null || !NAME_PATTERN.matcher(name).matches()) {
                throw BotException.invalid("Invalid tool name: " + name);
            }
            Entry registered = next.put(name, new Entry(tool, definition));
            if (registered != null && registered.tool() != tool) {
                throw BotException.conflict("Tool name conflict: " + name);
            }
            names.add(name);
        }
        snapshot = new Snapshot(next);
        return List.copyOf(names);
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
        if (next.values().removeIf(entry -> targets.contains(entry.tool()))) {
            snapshot = new Snapshot(next);
        }
    }

    // ════ Records ═════════════════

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
