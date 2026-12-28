package com.zincoid.nullbot.core.bot.plugin.loader;

import com.zincoid.nullbot.api.exception.BotException;
import com.zincoid.nullbot.api.util.AtomicFiles;
import lombok.extern.slf4j.Slf4j;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Stream;

/**
 * 插件目录只负责源 JAR 的扫描、安装、删除与临时文件清理。
 * <p>Manages source JARs and temporary files independently of running plugin instances.</p>
 *
 * @param root the absolute plugin directory
 */
@Slf4j
record PluginDirectory(Path root) {

    private static final String UPLOAD_PREFIX = ".upload-";
    private static final String COPY_PREFIX = ".plugin-";
    private static final String TEMP_SUFFIX = ".tmp";

    Map<String, Path> scan() {
        if (!Files.isDirectory(root)) return Map.of();
        Map<String, Path> jars = new LinkedHashMap<>();
        try (Stream<Path> files = Files.list(root)) {
            for (Path file : files.filter(Files::isRegularFile).sorted().toList()) {
                String name = file.getFileName().toString();
                if (!name.endsWith(".jar")) continue;
                if (PluginJarName.isValid(name)) {
                    jars.put(name, file);
                } else {
                    log.warn("Skipping invalid plugin filename: {}", name);
                }
            }
        } catch (IOException e) {
            throw BotException.internal("Cannot list plugin directory: " + root, e);
        }
        return jars;
    }

    Path requireJar(String name) {
        Path jar = root.resolve(name);
        if (!Files.isRegularFile(jar)) throw BotException.notFound("Plugin not found: " + name);
        return jar;
    }

    Path install(String name, InputStream source) {
        Path target = root.resolve(name);
        if (Files.exists(target)) throw BotException.conflict("Plugin already exists: " + name);
        Path temp = null;
        try {
            Files.createDirectories(root);
            temp = Files.createTempFile(root, UPLOAD_PREFIX, TEMP_SUFFIX);
            Files.copy(source, temp, StandardCopyOption.REPLACE_EXISTING);
            AtomicFiles.moveNew(temp, target);
            temp = null;
            return target;
        } catch (FileAlreadyExistsException e) {
            throw BotException.conflict("Plugin already exists: " + name, e);
        } catch (IOException e) {
            throw BotException.internal("Cannot install plugin jar: " + name, e);
        } finally {
            if (temp != null) {
                deleteTemp(temp);
            }
        }
    }

    boolean delete(String name) {
        Path jar = root.resolve(name);
        if (!Files.isRegularFile(jar)) return false;
        try {
            return Files.deleteIfExists(jar);
        } catch (IOException e) {
            throw BotException.internal("Cannot delete plugin jar: " + name, e);
        }
    }

    void cleanStaleCopies() {
        if (!Files.isDirectory(root)) return;
        try (Stream<Path> files = Files.list(root)) {
            files.filter(Files::isRegularFile)
                    .filter(PluginDirectory::isTempFile)
                    .forEach(PluginDirectory::deleteTemp);
        } catch (IOException e) {
            log.warn("Cannot clean plugin temp files: {}", root, e);
        }
    }

    static Path createCopy(Path source) throws IOException {
        Path copy = Files.createTempFile(source.getParent(), COPY_PREFIX, TEMP_SUFFIX);
        try {
            return Files.copy(source, copy, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException | RuntimeException | Error e) {
            deleteTemp(copy);
            throw e;
        }
    }

    static void deleteTemp(Path path) {
        try {
            Files.deleteIfExists(path);
        } catch (IOException e) {
            log.warn("Plugin temp file delete failed: {}", path, e);
            path.toFile().deleteOnExit();
        }
    }

    private static boolean isTempFile(Path path) {
        String name = path.getFileName().toString();
        return (name.startsWith(COPY_PREFIX) || name.startsWith(UPLOAD_PREFIX))
                && name.endsWith(TEMP_SUFFIX);
    }
}
