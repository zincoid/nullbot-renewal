package com.zincoid.nullbot.core.bot.plugin.loader;

import com.zincoid.nullbot.core.bot.cmd.Cmd;
import com.zincoid.nullbot.core.bot.cmd.dispatch.CmdRegistry;
import com.zincoid.nullbot.core.bot.plugin.Plugin;
import com.zincoid.nullbot.core.bot.plugin.PluginConfigProperties;
import com.zincoid.nullbot.core.bot.plugin.PluginResources;
import com.zincoid.nullbot.core.module.ai.tool.ToolRegistry;
import com.zincoid.nullbot.core.platform.configuration.PluginProperties;
import com.zincoid.nullbot.core.platform.exception.BotException;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.ServiceConfigurationError;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * 外部插件加载器：扫描插件目录，校验并注册插件指令与 AI 工具，支持运行时启停、重载、目录重扫、上传与删除。
 * <p>External plugin loader: scans the plugin directory, validates and registers plugin commands and AI tools,
 * and supports runtime enable, disable, reload, directory rescan, install, and delete.</p>
 */
@Slf4j
@Component
public class PluginLoader {

    private static final int API_MAJOR = 2;
    private static final int API_MINOR = 0;
    private static final Pattern API_VERSION_PATTERN = Pattern.compile("(0|[1-9][0-9]*)\\.(0|[1-9][0-9]*)");

    private final CmdRegistry cmdRegistry;
    private final ToolRegistry toolRegistry;
    private final PluginProperties properties;
    private final PluginContextFactory contexts;

    private final PluginDirectory directory;
    private final PluginStateStore state;
    private final Map<String, LoadedPlugin> loaded = new LinkedHashMap<>();
    private final Map<String, String> failures = new HashMap<>();

    /**
     * 创建插件加载器并固定插件目录。
     * <p>Creates the plugin loader and resolves the plugin directory.</p>
     *
     * @param cmdRegistry  the command registry
     * @param toolRegistry the AI tool registry
     * @param properties   the plugin properties
     * @param contexts     the plugin context factory
     */
    public PluginLoader(CmdRegistry cmdRegistry,
                        ToolRegistry toolRegistry,
                        PluginProperties properties,
                        PluginContextFactory contexts) {
        this.cmdRegistry = cmdRegistry;
        this.toolRegistry = toolRegistry;
        this.properties = properties;
        this.contexts = contexts;
        this.directory = new PluginDirectory(Path.of(properties.getDir()).toAbsolutePath().normalize());
        this.state = new PluginStateStore(directory.root());
    }

    // ════ Load ════════════════════

    /**
     * 在应用就绪后加载插件目录中的全部 JAR，跳过已禁用的 JAR。
     * <p>Loads all jars in the plugin directory after the application is ready, skipping disabled jars.</p>
     */
    @EventListener(ApplicationReadyEvent.class)
    public synchronized void load() {
        state.load();
        if (!properties.isEnabled()) {
            log.info("Plugin loading disabled");
            return;
        }
        if (loaded.isEmpty()) directory.cleanStaleCopies();
        try {
            rescan();
        } catch (BotException e) {
            log.error("Cannot list plugin directory: {}", directory.root(), e);
        }
    }

    // ════ List ════════════════════

    /**
     * 列出已加载插件，按插件 ID 排序。
     * <p>Lists the loaded plugins, sorted by plugin id.</p>
     *
     * @return the loaded plugin statuses
     */
    public synchronized List<PluginStatus> loaded() {
        return loaded.values().stream()
                .map(LoadedPlugin::status)
                .sorted(Comparator.comparing(PluginStatus::id))
                .toList();
    }

    /**
     * 列出插件目录中的 JAR 及其加载状态。
     * <p>Lists the jars in the plugin directory and their load states.</p>
     *
     * @return the plugin statuses sorted by jar name
     */
    public synchronized List<PluginStatus> list() {
        List<PluginStatus> result = new ArrayList<>();
        for (LoadedPlugin item : loaded.values()) result.add(item.status());
        for (String name : directory.scan().keySet()) {
            if (loaded.containsKey(name)) continue;
            String id = state.pluginId(name);
            if (state.isDisabled(name)) {
                result.add(PluginStatus.disabled(name, id));
                continue;
            }
            String error = failures.get(name);
            result.add(error == null
                    ? PluginStatus.available(name, id)
                    : PluginStatus.failed(name, id, error));
        }
        result.sort(Comparator.comparing(PluginStatus::jar));
        return result;
    }

    /**
     * 返回插件数据目录，不创建目录。
     * <p>Returns the plugin data directory without creating it.</p>
     *
     * @param jarName the plugin jar filename
     * @return the data directory, or empty when the plugin id is unknown
     */
    public synchronized Optional<Path> dataDir(String jarName) {
        String name = validateJarName(jarName);
        LoadedPlugin current = loaded.get(name);
        String id = current == null ? state.pluginId(name) : current.id();
        return Optional.ofNullable(id).map(directory.root()::resolve);
    }

    /**
     * 是否允许加载插件，由 {@code bot.plugin.enabled} 控制。
     * <p>Whether plugin loading is allowed, controlled by {@code bot.plugin.enabled}.</p>
     *
     * @return true when plugin loading is enabled
     */
    public boolean isEnabled() {
        return properties.isEnabled();
    }

    // ════ Manage ══════════════════

    /**
     * 启用并加载指定 JAR，已加载时仅清除禁用状态。
     * <p>Enables and loads the given jar, clearing only the disabled state when already loaded.</p>
     *
     * @param jarName the plugin jar filename
     */
    public synchronized void enable(String jarName) {
        requireEnabled();
        String name = validateJarName(jarName);
        if (loaded.containsKey(name)) {
            state.setDisabled(name, false);
            return;
        }
        Path jar = directory.requireJar(name);
        state.setDisabled(name, false);
        loadPlugin(name, jar);
    }

    /**
     * 卸载并禁用指定 JAR，禁用状态写入插件目录的 {@code disabled.txt}。
     * <p>Unloads and disables the given jar, persisting the state to {@code disabled.txt} in the plugin directory.</p>
     *
     * @param jarName the plugin jar filename
     */
    public synchronized void disable(String jarName) {
        requireEnabled();
        String name = validateJarName(jarName);
        LoadedPlugin current = loaded.get(name);
        if (current == null) directory.requireJar(name);
        state.setDisabled(name, true);
        failures.remove(name);
        if (current != null) unloadInternal(current);
        log.info("Plugin disabled: {}", name);
    }

    /**
     * 重新加载已加载的插件 JAR。
     * <p>Reloads a loaded plugin jar.</p>
     *
     * @param jarName the plugin jar filename
     */
    public synchronized void reload(String jarName) {
        requireEnabled();
        String name = validateJarName(jarName);
        LoadedPlugin current = loaded.get(name);
        if (current == null)
            throw BotException.conflict("Plugin is not loaded: " + name);
        Path jar = directory.requireJar(name);
        unloadInternal(current);
        loadPlugin(name, jar);
    }

    /**
     * 重新扫描插件目录：加载新增、重载变更、卸载已删除的插件。
     * <p>Rescans the plugin directory: loads new jars, reloads changed jars,
     * and unloads deleted jars.</p>
     */
    public synchronized void reloadAll() {
        requireEnabled();
        state.load();
        rescan();
    }

    /**
     * 安装上传的插件 JAR，写入插件目录并立即加载；加载失败时保留 JAR。
     * <p>Installs an uploaded plugin jar, writes it to the plugin directory, and loads it immediately;
     * the jar is kept when loading fails.</p>
     *
     * @param jarName the plugin jar filename
     * @param source  the uploaded jar content; the caller closes the stream
     * @return the installed plugin status
     */
    public synchronized PluginStatus install(String jarName, InputStream source) {
        requireEnabled();
        String name = validateJarName(jarName);
        if (loaded.containsKey(name)) throw BotException.conflict("Plugin already exists: " + name);
        Path target = directory.install(name, source);
        state.setDisabled(name, false);
        failures.remove(name);
        try {
            loadPlugin(name, target);
        } catch (BotException e) {
            PluginStatus status = PluginStatus.failed(name, state.pluginId(name),
                    failures.getOrDefault(name, message(e)));
            log.info("Plugin installed: {} ({})", name, status.state());
            return status;
        }
        PluginStatus status = loaded.get(name).status();
        log.info("Plugin installed: {} ({})", name, status.state());
        return status;
    }

    /**
     * 删除插件源 JAR 并卸载运行中的副本，保留插件数据目录。
     * <p>Deletes the source JAR and unloads its running copy, keeping the plugin data directory.</p>
     *
     * @param jarName the plugin jar filename
     * @return true when a plugin jar was deleted
     */
    public synchronized boolean delete(String jarName) {
        requireEnabled();
        String name = validateJarName(jarName);
        LoadedPlugin current = loaded.get(name);
        if (!directory.delete(name) && current == null) return false;
        if (current != null) unloadInternal(current);
        failures.remove(name);
        state.removeId(name);
        try {
            state.setDisabled(name, false);
        } catch (BotException e) {
            log.warn("Cannot clear plugin state: {}", name, e);
        }
        log.info("Plugin deleted: {}", name);
        return true;
    }

    // ════ Unload ══════════════════

    /**
     * 关闭时逆序停止插件并关闭各自的类加载器。
     * <p>Stops plugins in reverse order and closes their classloaders on shutdown.</p>
     */
    @PreDestroy
    public synchronized void unload() {
        List<LoadedPlugin> snapshot = new ArrayList<>(loaded.values());
        for (int i = snapshot.size() - 1; i >= 0; i--) unloadInternal(snapshot.get(i));
    }

    private void unloadInternal(LoadedPlugin item) {
        item.contributions().unregister(cmdRegistry, toolRegistry);
        try {
            stopQuietly(item.plugin(), item.id());
        } finally {
            item.jar().close();
            loaded.remove(item.jarName());
        }
        log.info("Plugin unloaded: {}", item.id());
    }

    // ════ Load helpers ════════════

    private void loadPlugin(String name, Path jar) {
        LoadedPlugin item;
        try {
            item = loadJar(jar);
        } catch (Exception | LinkageError | ServiceConfigurationError e) {
            BotException failure = e instanceof BotException cause
                    ? cause : BotException.internal("Plugin load failed: " + message(e), e);
            failures.put(name, message(failure));
            log.error("Plugin load failed: {} - {}", name, message(failure), failure);
            throw failure;
        }
        loaded.put(name, item);
        failures.remove(name);
        PluginStatus status = item.status();
        log.info("Plugin loaded: [API {}] {} v{} (cmd={}, tool={})",
                status.apiVersion(), status.id(), status.version(),
                status.cmds().size(), status.tools().size());
    }

    private LoadedPlugin loadJar(Path source) throws IOException {
        PluginJar jar = PluginJar.open(source);
        try {
            return startAndRegister(jar);
        } catch (IOException | RuntimeException | Error e) {
            jar.close();
            throw e;
        }
    }

    private LoadedPlugin startAndRegister(PluginJar jar) throws IOException {
        Plugin plugin = jar.loadProvider();
        String id = plugin.id();
        if (!PluginStateStore.isValidId(id))
            throw BotException.invalid("Invalid plugin id: " + id);
        if (loaded.values().stream().anyMatch(item -> item.id().equals(id)))
            throw BotException.conflict("Duplicate plugin id: " + id);
        String apiVersion = plugin.apiVersion();
        if (!supportsApi(apiVersion))
            throw BotException.invalid("Unsupported apiVersion for " + jar.name()
                    + ": '" + apiVersion + "', host API " + API_MAJOR + "." + API_MINOR);
        String version = plugin.version();

        Path dataDir = directory.root().resolve(id);
        Files.createDirectories(dataDir);
        state.setId(jar.name(), id);
        extractDefaultConfig(plugin.getClass(), id, dataDir);
        plugin.start(contexts.create(dataDir, jar.loader(), jar.copy()));

        try {
            PluginContributions contributions = PluginContributions.collect(plugin);
            List<String> cmds = contributions.cmds().stream()
                    .map(Cmd::name)
                    .distinct()
                    .collect(Collectors.toUnmodifiableList());
            List<String> tools = contributions.register(cmdRegistry, toolRegistry);
            PluginStatus status = PluginStatus.loaded(jar.name(), id, version, apiVersion, cmds, tools);
            return new LoadedPlugin(jar, plugin, contributions, status);
        } catch (RuntimeException | Error e) {
            stopQuietly(plugin, id);
            throw e;
        }
    }

    private static void extractDefaultConfig(Class<?> type, String id, Path dataDir) {
        if (type.getResource(PluginConfigProperties.RESOURCE) == null) return;
        try {
            PluginResources.extract(type, PluginConfigProperties.RESOURCE, dataDir);
        } catch (BotException e) {
            log.warn("Plugin default config unavailable: {}", id, e);
        }
    }

    private static boolean supportsApi(String version) {
        if (version == null) return false;
        Matcher matcher = API_VERSION_PATTERN.matcher(version);
        if (!matcher.matches()) return false;
        try {
            int major = Integer.parseInt(matcher.group(1));
            int minor = Integer.parseInt(matcher.group(2));
            return major == API_MAJOR && minor <= API_MINOR;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    // ════ Rescan ══════════════════

    /**
     * 重新扫描目录并同步插件状态，调用方需持有当前加载器的监视器。
     * <p>Rescans the directory and synchronizes plugin state; callers must hold the loader monitor.</p>
     */
    private void rescan() {
        log.info("Plugin scanning...");
        Map<String, Path> byName = directory.scan();

        int unloaded = 0;
        List<LoadedPlugin> snapshot = new ArrayList<>(loaded.values());
        for (int i = snapshot.size() - 1; i >= 0; i--) {
            LoadedPlugin item = snapshot.get(i);
            Path source = byName.get(item.jarName());
            if (source == null
                    || state.isDisabled(item.jarName())
                    || item.jar().isModified(source)) {
                unloadInternal(item);
                unloaded++;
            }
        }

        failures.keySet().removeIf(name ->
                !byName.containsKey(name) || state.isDisabled(name));

        int before = loaded.size();
        int failed = 0;
        for (Map.Entry<String, Path> entry : byName.entrySet()) {
            String name = entry.getKey();
            if (state.isDisabled(name)) {
                log.info("Plugin disabled: {}", name);
                continue;
            }
            if (loaded.containsKey(name)) continue;
            Path source = entry.getValue();
            if (!Files.isRegularFile(source)) {
                failures.remove(name);
                continue;
            }
            try {
                loadPlugin(name, source);
            } catch (BotException ignored) {
                failed++;
            }
        }
        log.info("Plugin scanned: loaded={}, unloaded={}, failed={}",
                loaded.size() - before, unloaded, failed);
    }

    // ════ Helpers ═════════════════

    private static String validateJarName(String jarName) {
        if (!PluginJarName.isValid(jarName))
            throw BotException.invalid("Invalid plugin jar: " + jarName);
        return jarName;
    }

    private void requireEnabled() {
        if (!properties.isEnabled())
            throw BotException.unavailable("Plugin loading is disabled");
    }

    private static String message(Throwable e) {
        String message = e.getMessage();
        return message == null || message.isBlank() ? e.getClass().getSimpleName() : message;
    }

    private static void stopQuietly(Plugin plugin, String id) {
        try {
            plugin.stop();
        } catch (Exception | LinkageError | ServiceConfigurationError e) {
            log.warn("Plugin stop failed: {}", id, e);
        }
    }
}
