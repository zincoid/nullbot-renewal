package com.zincoid.nullbot.api;

import com.zincoid.nullbot.api.ai.model.Model;
import com.zincoid.nullbot.api.http.HttpService;
import com.zincoid.nullbot.api.render.PluginRenderer;
import com.zincoid.nullbot.api.service.ConfigOperations;
import com.zincoid.nullbot.api.service.FileOperations;
import com.zincoid.nullbot.api.service.GroupOperations;
import com.zincoid.nullbot.api.service.GroupSettingOperations;
import com.zincoid.nullbot.api.service.LanguageResolver;
import com.zincoid.nullbot.api.service.QuoteOperations;
import com.zincoid.nullbot.api.service.UserOperations;
import com.zincoid.nullbot.api.service.UserSettingOperations;

import java.nio.file.Path;

/**
 * 插件可用的宿主服务白名单。
 * <p>Whitelist of host services available to a plugin.
 */
public interface PluginContext {

    // ════ Plugin ══════════════════

    /**
     * 插件启动时读取的配置快照，修改 config.properties 后需重载插件。
     * <p>Snapshot taken at startup. Reload the plugin after editing config.properties.
     *
     * @return the plugin config snapshot
     */
    PluginConfigProperties properties();

    /**
     * 插件专用数据目录，由宿主创建。
     * <p>Plugin-specific data directory, created by the host.
     *
     * @return the plugin data directory
     */
    Path dataDir();

    // ════ Data ════════════════════

    /**
     * 用户记录服务。
     * <p>User record service.
     *
     * @return the user service
     */
    UserOperations users();

    /**
     * 群记录服务。
     * <p>Group record service.
     *
     * @return the group service
     */
    GroupOperations groups();

    /**
     * 用户设置服务。
     * <p>User setting service.
     *
     * @return the user setting service
     */
    UserSettingOperations userSettings();

    /**
     * 群设置服务。
     * <p>Group setting service.
     *
     * @return the group setting service
     */
    GroupSettingOperations groupSettings();

    /**
     * 回复语言服务。
     * <p>Reply language service.
     *
     * @return the language service
     */
    LanguageResolver languages();

    // ════ Content ═════════════════

    /**
     * 语录服务。
     * <p>Quote service.
     *
     * @return the quote service
     */
    QuoteOperations quotes();

    /**
     * 文件记录与磁盘存储服务。
     * <p>File record and disk storage service.
     *
     * @return the file service
     */
    FileOperations files();

    /**
     * 配置存储服务。
     * <p>Configuration store service.
     *
     * @return the config service
     */
    ConfigOperations config();

    // ════ Capabilities ════════════

    /**
     * 模型调用端口。
     * <p>Model invocation port.
     *
     * @return the model
     */
    Model model();

    /**
     * 宿主 HTTP 服务。
     * <p>Host HTTP service.
     *
     * @return the host HTTP service
     */
    HttpService http();

    /**
     * 插件图片渲染器，可渲染原始 SVG 或预编译 JTE 模板。
     * <p>Plugin image renderer that renders raw SVG or precompiled JTE templates.
     *
     * @return the plugin renderer
     */
    PluginRenderer renderer();
}
