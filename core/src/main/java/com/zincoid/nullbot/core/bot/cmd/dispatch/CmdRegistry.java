package com.zincoid.nullbot.core.bot.cmd.dispatch;

import com.zincoid.nullbot.core.bot.cmd.Cmd;
import com.zincoid.nullbot.core.bot.cmd.CmdMapping;
import com.zincoid.nullbot.core.platform.configuration.CmdProperties;
import com.zincoid.nullbot.core.platform.exception.BotException;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 按指令名索引 {@link Cmd} 的注册表。
 * <p>Registry of {@link Cmd} beans indexed by command names.</p>
 */
@Slf4j
@Component
public class CmdRegistry {

    @Getter
    private final List<String> builtinNames;
    private volatile Map<String, Cmd> cmdMap = Map.of();
    private final CmdProperties cmdProperties;

    public CmdRegistry(CmdProperties cmdProperties, List<Cmd> cmds) {
        this.cmdProperties = cmdProperties;
        register(cmds);
        this.builtinNames = getNames();
        log.info("Built-in commands registered: {}", builtinNames.size());
    }

    // ════ Get ═════════════════════

    /**
     * 按名称查找指令。
     * <p>Looks up a command by name.</p>
     *
     * @param name the command name
     * @return the command, or null when unknown
     */
    public Cmd get(String name) {
        return name == null ? null : cmdMap.get(key(name));
    }

    /**
     * 返回所有已注册指令的首个名称，按字母顺序排列。
     * <p>Returns the first name of every registered command, sorted alphabetically.</p>
     *
     * @return the sorted command names
     */
    public List<String> getNames() {
        return cmdMap.values().stream()
                .distinct()
                .map(Cmd::name)
                .sorted(String.CASE_INSENSITIVE_ORDER)
                .toList();
    }

    // ════ Register ════════════════

    /**
     * 原子注册一组指令，任一定义非法或名称冲突时整组不注册。
     * <p>Registers a group of cmds atomically; rejects the whole group when any entry is invalid or conflicts.</p>
     *
     * @param cmds the cmds to register
     */
    public synchronized void register(Collection<Cmd> cmds) {
        if (cmds == null || cmds.isEmpty()) return;
        Map<String, Cmd> next = new LinkedHashMap<>(cmdMap);
        for (Cmd cmd : cmds) {
            if (cmd == null) throw BotException.invalid("Command must not be null");
            CmdMapping mapping = cmd.getClass().getAnnotation(CmdMapping.class);
            if (mapping == null || mapping.value().length == 0)
                throw BotException.invalid("Missing @CmdMapping: " + cmd.getClass().getSimpleName());
            for (String name : mapping.value()) {
                if (name == null || name.isBlank())
                    throw BotException.invalid("Invalid command name: " + cmd.getClass().getSimpleName());
                String key = key(name);
                Cmd registered = next.putIfAbsent(key, cmd);
                if (registered != null && registered != cmd)
                    throw BotException.conflict("Command name conflict: " + name);
            }
        }
        cmdMap = Map.copyOf(next);
    }

    /**
     * 按指令实例反注册其全部名称。
     * <p>Unregisters every name mapped to the given command instances.</p>
     *
     * @param cmds the command instances to remove
     */
    public synchronized void unregister(Collection<Cmd> cmds) {
        if (cmds == null || cmds.isEmpty()) return;
        Set<Cmd> targets = Collections.newSetFromMap(new IdentityHashMap<>());
        targets.addAll(cmds);
        Map<String, Cmd> next = new LinkedHashMap<>(cmdMap);
        if (next.values().removeIf(targets::contains)) cmdMap = Map.copyOf(next);
    }

    private String key(String name) {
        return cmdProperties.isIgnoreCase() ? name.toLowerCase(Locale.ROOT) : name;
    }
}
