package com.zincoid.nullbot.plugin;

import com.zincoid.nullbot.api.Plugin;

import java.io.IOException;
import java.lang.reflect.Modifier;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ServiceLoader;
import java.util.jar.Attributes;
import java.util.jar.JarFile;
import java.util.regex.Pattern;

/**
 * 复制插件前，仅用公共契约和最终 JAR 验证入口、版本与类隔离。
 * <p>Checks the provider, version and class isolation using only the API and the packaged JAR.</p>
 */
final class PluginJarCheck {

    private static final String SERVICE = "META-INF/services/" + Plugin.class.getName();
    private static final Pattern HOST_CLASS = Pattern.compile(
            "(?:META-INF/versions/\\d+/)?com/zincoid/nullbot/(?!plugin/).*\\.class");

    static void main(String[] args) throws IOException {
        Path path = Path.of(args[0]);
        try (
                JarFile jar = new JarFile(path.toFile());
                var loader = new URLClassLoader(new URL[]{path.toUri().toURL()}, Plugin.class.getClassLoader())
        ) {
            var attributes = jar.getManifest().getMainAttributes();
            if (!args[1].equals(attributes.getValue(Attributes.Name.IMPLEMENTATION_VERSION))) {
                throw new IllegalStateException("Unexpected plugin version in " + path);
            }
            checkEntries(jar);
            var providerType = ServiceLoader.load(Plugin.class, loader).stream()
                    .findFirst().orElseThrow().type();
            String entry = providerType.getName().replace('.', '/') + ".class";
            if (providerType.getClassLoader() != loader || jar.getJarEntry(entry) == null) {
                throw new IllegalStateException("Provider missing from " + path + ": " + entry);
            }
            if (Modifier.isAbstract(providerType.getModifiers())) {
                throw new IllegalStateException("Abstract plugin provider in " + path + ": " + providerType.getName());
            }
        }
    }

    private static void checkEntries(JarFile jar) throws IOException {
        int descriptors = 0;
        var entries = jar.entries();
        while (entries.hasMoreElements()) {
            String name = entries.nextElement().getName();
            if (HOST_CLASS.matcher(name).matches()) {
                throw new IllegalStateException("Plugin bundles host class: " + name);
            }
            if (name.startsWith("META-INF/services/com.zincoid.nullbot.")) {
                descriptors++;
            }
        }
        var descriptor = jar.getJarEntry(SERVICE);
        if (descriptors != 1 || descriptor == null) {
            throw new IllegalStateException("Expected only " + SERVICE + " in " + jar.getName());
        }
        try (var in = jar.getInputStream(descriptor)) {
            long count = new String(in.readAllBytes(), StandardCharsets.UTF_8).lines()
                    .map(line -> line.split("#", 2)[0].strip())
                    .filter(line -> !line.isEmpty())
                    .count();
            if (count != 1) throw new IllegalStateException("Expected one provider in " + jar.getName());
        }
    }
}
