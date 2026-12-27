package com.zincoid.nullbot.core.console.service;

import com.zincoid.nullbot.core.bot.plugin.loader.PluginLoader;
import com.zincoid.nullbot.core.platform.exception.BotException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;

/**
 * 解析插件数据目录和控制台相对路径。检查真实路径时保留原始路径供列表和下载使用。
 * <p>Checks real paths against the plugin data root while preserving the requested paths
 * for directory listings and downloads.</p>
 */
@Component
@RequiredArgsConstructor
class PluginDataPaths {

    private final PluginLoader pluginLoader;

    // ════ Resolve ═════════════════

    /**
     * 根据插件加载器记录的 ID 定位数据目录，首次访问时创建。
     * <p>Finds the data directory by plugin ID and creates it on first access.</p>
     *
     * @param jar the plugin jar filename
     * @return the real path of the data root
     */
    Path root(String jar) {
        Path root = pluginLoader.dataDir(jar).orElseThrow(() ->
                BotException.notFound("Plugin data unavailable: " + jar));
        try {
            Files.createDirectories(root);
            return root.toRealPath();
        } catch (IOException e) {
            throw BotException.internal("Cannot access plugin data directory: " + e.getMessage(), e);
        }
    }

    static Path directory(Path root, String relative) {
        Path path = resolve(root, relative);
        if (!Files.exists(path, LinkOption.NOFOLLOW_LINKS))
            throw BotException.notFound("Directory not found: " + relative);
        Path real = real(root, path, relative);
        if (!Files.isDirectory(real))
            throw BotException.notFound("Directory not found: " + relative);
        return path;
    }

    static Path file(Path root, String path) {
        Path target = resolve(root, path);
        if (!Files.exists(target, LinkOption.NOFOLLOW_LINKS))
            throw BotException.notFound("File not found: " + path);
        Path real = real(root, target, path);
        if (!Files.isRegularFile(real))
            throw BotException.notFound("File not found: " + path);
        return target;
    }

    static String childName(String raw, boolean trim) {
        String value = trim && raw != null ? raw.trim() : raw;
        if (value == null || value.indexOf('/') >= 0 || value.indexOf('\\') >= 0
                || isInvalidSegment(value))
            throw BotException.invalid("Invalid name: " + raw);
        if (value.length() > 255)
            throw BotException.invalid("Name too long");
        return value;
    }

    static String relative(Path root, Path path) {
        return root.relativize(path).toString().replace('\\', '/');
    }

    static Path requireInside(Path root, Path target, String relative) throws IOException {
        Path value = target.toRealPath();
        if (!value.startsWith(root)) throw invalidPath(relative);
        return value;
    }

    // ════ Helpers ═════════════════

    private static Path resolve(Path root, String relative) {
        if (relative == null || relative.isEmpty()) return root;
        if (relative.indexOf('\0') >= 0 || relative.indexOf('\\') >= 0)
            throw invalidPath(relative);
        Path target = root;
        for (String segment : relative.split("/", -1)) {
            if (isInvalidSegment(segment))
                throw invalidPath(relative);
            target = target.resolve(segment);
        }
        target = target.normalize();
        if (!target.startsWith(root))
            throw invalidPath(relative);
        return target;
    }

    private static Path real(Path root, Path target, String relative) {
        try {
            return requireInside(root, target, relative);
        } catch (NoSuchFileException e) {
            throw BotException.notFound("Path not found: " + relative);
        } catch (IOException e) {
            throw BotException.internal("Cannot resolve path: " + e.getMessage(), e);
        }
    }

    private static boolean isInvalidSegment(String segment) {
        return segment.isEmpty() || ".".equals(segment) || "..".equals(segment)
                || segment.chars().anyMatch(Character::isISOControl)
                || (File.separatorChar == '\\' && segment.indexOf(':') >= 0);
    }

    private static BotException invalidPath(String relative) {
        return BotException.invalid("Invalid path: " + relative);
    }
}
