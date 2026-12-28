package com.zincoid.nullbot.api;

import com.zincoid.nullbot.api.ai.tool.Tool;
import com.zincoid.nullbot.api.cmd.Cmd;

import java.util.List;

/**
 * 外部插件入口：一个 JAR 提供一个实现，通过 ServiceLoader 加载。
 * <p>External plugin entry point: one implementation per JAR, loaded through ServiceLoader.</p>
 */
public interface Plugin {

    /**
     * 插件唯一标识，用于日志和插件数据目录。
     * <p>Unique plugin id, used for logs and the plugin data directory.</p>
     *
     * @return the plugin id
     */
    String id();

    /**
     * 默认读取插件 JAR 清单的 {@code Implementation-Version}，缺失或空白时返回 {@code dev}。
     * <p>Reads the JAR manifest version by default and uses {@code dev} when the value is missing or blank.</p>
     *
     * @return the plugin version
     */
    default String version() {
        Package type = getClass().getPackage();
        String version = type == null ? null : type.getImplementationVersion();
        return version == null || version.isBlank() ? "dev" : version;
    }

    /**
     * 插件要求的最低宿主 API 版本。仅在使用高于 2.0 的接口时覆写。
     * <p>Minimum host API version required by the plugin. Override only when using APIs added after 2.0.</p>
     *
     * @return the minimum required API version in {@code major.minor} format
     */
    default String apiVersion() {
        return "2.0";
    }

    /**
     * 宿主在 {@link #start(PluginContext)} 后收集指令，仅提供工具时返回空列表。
     * <p>Supplies commands after {@link #start(PluginContext)}, or an empty list for a tool-only plugin.</p>
     *
     * @return the commands to register
     */
    default List<Cmd> cmds() {
        return List.of();
    }

    /**
     * 宿主在 {@link #start(PluginContext)} 后收集工具，工具名必须全局唯一。
     * <p>Supplies tools with globally unique names after {@link #start(PluginContext)}.</p>
     *
     * @return the tools to register, or an empty list
     */
    default List<Tool> tools() {
        return List.of();
    }

    /**
     * 宿主校验 API 版本后启动插件，随后获取并注册指令和工具。
     * <p>Starts the plugin after API validation and before collecting and registering commands and tools.</p>
     *
     * @param context the host services exposed to the plugin
     */
    default void start(PluginContext context) {
    }

    /**
     * 插件停止，在卸载时调用。
     * <p>Stops the plugin when it is unloaded.</p>
     */
    default void stop() {
    }
}
