package com.zincoid.nullbot.core.console.service;

import com.zincoid.nullbot.core.console.dto.PluginConfigView;
import com.zincoid.nullbot.core.platform.exception.BotException;
import com.zincoid.nullbot.core.platform.util.AtomicFiles;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.Properties;

/**
 * 读写插件的 {@code config.properties}。仅用 {@link Properties} 校验语法，原样保存注释和排版。
 * <p>Validates the properties syntax without reformatting the original text or dropping comments.</p>
 */
@Service
@RequiredArgsConstructor
public class PluginConfigService {

    private static final String CONFIG_FILE = "config.properties";
    private static final int MAX_CONFIG_BYTES = 256 * 1024;

    private final PluginDataPaths paths;

    // ════ Config ══════════════════

    /**
     * 读取插件配置文件。
     * <p>Reads the plugin configuration file.</p>
     *
     * @param jar the plugin jar filename
     * @return the config content and whether the file exists
     */
    public PluginConfigView read(String jar) {
        Path file = configFile(paths.root(jar));
        if (!Files.exists(file, LinkOption.NOFOLLOW_LINKS))
            return new PluginConfigView("", false);
        try {
            if (Files.size(file) > MAX_CONFIG_BYTES)
                throw BotException.invalid("Plugin config is too large");
            return new PluginConfigView(
                    Files.readString(file, StandardCharsets.UTF_8), true);
        } catch (IOException e) {
            throw BotException.internal("Cannot read plugin config: " + e.getMessage(), e);
        }
    }

    /**
     * 保存插件配置文件。
     * <p>Saves the plugin configuration file.</p>
     *
     * @param jar     the plugin jar filename
     * @param content the raw properties content
     * @return the saved config view
     */
    public PluginConfigView write(String jar, String content) {
        if (content == null)
            throw BotException.invalid("Config content is required");
        if (content.getBytes(StandardCharsets.UTF_8).length > MAX_CONFIG_BYTES)
            throw BotException.invalid("Plugin config is too large");
        validateProperties(content);
        Path file = configFile(paths.root(jar));
        try {
            AtomicFiles.write(file, temp -> Files.writeString(temp, content, StandardCharsets.UTF_8));
            return new PluginConfigView(content, true);
        } catch (IOException e) {
            throw BotException.internal("Cannot write plugin config: " + e.getMessage(), e);
        }
    }

    // ════ Helpers ═════════════════

    private static void validateProperties(String content) {
        try {
            new Properties().load(new StringReader(content));
        } catch (IOException | IllegalArgumentException e) {
            throw BotException.invalid("Invalid properties file: " + e.getMessage(), e);
        }
    }

    private static Path configFile(Path root) {
        Path file = root.resolve(CONFIG_FILE);
        if (Files.isSymbolicLink(file))
            throw BotException.invalid("Plugin config must not be a symbolic link");
        if (Files.exists(file, LinkOption.NOFOLLOW_LINKS)
                && !Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS))
            throw BotException.invalid("Plugin config is not a regular file");
        return file;
    }
}
