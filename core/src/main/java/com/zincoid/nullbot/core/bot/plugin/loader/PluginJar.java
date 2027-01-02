package com.zincoid.nullbot.core.bot.plugin.loader;

import com.zincoid.nullbot.api.Plugin;
import com.zincoid.nullbot.api.exception.BotException;
import lombok.extern.slf4j.Slf4j;

import java.io.IOException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.Enumeration;
import java.util.List;
import java.util.ServiceLoader;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.regex.Pattern;

/**
 * 每个插件独占一份临时副本和类加载器，运行期间也可以替换源 JAR。
 * <p>Owns the private copy and classloader of one plugin and tracks changes to its source JAR.
 *
 * @param name   the source filename
 * @param stamp  the file attributes observed before copying
 * @param copy   the private JAR copy
 * @param loader the classloader reading that copy
 */
@Slf4j
record PluginJar(String name, BasicFileAttributes stamp, Path copy, URLClassLoader loader)
        implements AutoCloseable {

    private static final Pattern HOST_PACKAGE = Pattern.compile(
            "(?:META-INF/versions/\\d+/)?com/zincoid/nullbot/(?!plugin/)");

    @Override
    public void close() {
        try {
            loader.close();
        } catch (IOException e) {
            log.warn("Plugin classloader close failed: {}", name, e);
        } finally {
            PluginDirectory.deleteTemp(copy);
        }
    }

    static PluginJar open(Path source) throws IOException {
        BasicFileAttributes stamp = Files.readAttributes(source, BasicFileAttributes.class);
        Path copy = PluginDirectory.createCopy(source);
        try {
            checkApiBundled(copy);
            URLClassLoader loader = new URLClassLoader(
                    new URL[]{copy.toUri().toURL()}, Plugin.class.getClassLoader());
            return new PluginJar(source.getFileName().toString(), stamp, copy, loader);
        } catch (IOException | RuntimeException | Error e) {
            PluginDirectory.deleteTemp(copy);
            throw e;
        }
    }

    Plugin loadProvider() {
        List<ServiceLoader.Provider<Plugin>> providers = ServiceLoader.load(Plugin.class, loader)
                .stream()
                .limit(2)
                .toList();
        if (providers.isEmpty()) throw BotException.invalid("Plugin provider missing");
        if (providers.size() > 1) throw BotException.invalid("Multiple plugin providers in one jar");
        return providers.getFirst().get();
    }

    boolean isModified(Path source) {
        try {
            BasicFileAttributes current = Files.readAttributes(source, BasicFileAttributes.class);
            return !stamp.lastModifiedTime().equals(current.lastModifiedTime()) || stamp.size() != current.size();
        } catch (IOException e) {
            log.warn("Cannot stat plugin jar: {}", source, e);
            return true;
        }
    }

    private static void checkApiBundled(Path jar) throws IOException {
        try (JarFile file = new JarFile(jar.toFile())) {
            Enumeration<JarEntry> entries = file.entries();
            while (entries.hasMoreElements()) {
                JarEntry entry = entries.nextElement();
                String name = entry.getName();
                if (!entry.isDirectory() && HOST_PACKAGE.matcher(name).lookingAt()) {
                    throw BotException.invalid("Plugin bundles host API: " + name);
                }
            }
        }
    }
}
