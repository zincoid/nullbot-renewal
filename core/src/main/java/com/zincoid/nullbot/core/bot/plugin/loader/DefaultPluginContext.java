package com.zincoid.nullbot.core.bot.plugin.loader;

import com.zincoid.nullbot.api.ai.model.Model;
import com.zincoid.nullbot.api.http.HttpService;
import com.zincoid.nullbot.api.render.PluginRenderer;
import com.zincoid.nullbot.api.service.GroupOperations;
import com.zincoid.nullbot.api.service.GroupSettingOperations;
import com.zincoid.nullbot.api.service.LanguageResolver;
import com.zincoid.nullbot.api.service.UserOperations;
import com.zincoid.nullbot.api.service.UserSettingOperations;
import com.zincoid.nullbot.core.bot.plugin.PluginConfigProperties;
import com.zincoid.nullbot.core.bot.plugin.PluginContext;
import com.zincoid.nullbot.core.module.common.QuoteService;
import com.zincoid.nullbot.core.module.config.ConfigService;
import com.zincoid.nullbot.core.module.file.FileService;

import java.nio.file.Path;

/**
 * {@link PluginContext} 的默认实现，按插件绑定独立数据目录。
 * <p>Default {@link PluginContext} implementation binding one data directory per plugin.</p>
 */
record DefaultPluginContext(
        FileService files,
        ConfigService config,
        Model model,
        UserOperations users,
        GroupOperations groups,
        UserSettingOperations userSettings,
        GroupSettingOperations groupSettings,
        QuoteService quotes,
        LanguageResolver languages,
        HttpService http,
        PluginRenderer renderer,
        PluginConfigProperties properties,
        Path dataDir
) implements PluginContext {
}
