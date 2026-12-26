package com.zincoid.nullbot.core.bot.plugin.loader;

import com.zincoid.nullbot.core.bot.plugin.Plugin;

/**
 * 已启动插件及其注册时的只读状态。列出插件时无需再次调用插件代码。
 * <p>Keeps the running instance and registration snapshot so listing plugins never invokes plugin code.</p>
 *
 * @param jar           the open JAR owned by this plugin
 * @param plugin        the started plugin instance
 * @param contributions the commands and tools to unregister
 * @param status        the status captured at registration
 */
record LoadedPlugin(PluginJar jar, Plugin plugin, PluginContributions contributions, PluginStatus status) {

    String jarName() {
        return jar.name();
    }

    String id() {
        return status.id();
    }
}
