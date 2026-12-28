package com.zincoid.nullbot.plugin;

import com.zincoid.nullbot.api.Plugin;
import com.zincoid.nullbot.spi.port.BotClient;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.jar.Attributes;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import java.util.jar.Manifest;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 按打包时的类路径运行插件检查器，确保入口只能从待检 JAR 加载。
 * <p>Runs the packaging check with only the API and SPI on the classpath.</p>
 */
class PluginJarCheckTests {

    @TempDir
    private Path dir;

    @Test
    void rejectsAbstractProvider() throws Exception {
        assertThat(check(AbstractPlugin.class, 1))
                .contains("Abstract plugin provider", AbstractPlugin.class.getName());
    }

    @Test
    void acceptsConcreteProviderWithoutCallingItsConstructor() throws Exception {
        check(ConcretePlugin.class, 0);
    }

    private String check(Class<? extends Plugin> provider, int expectedExit) throws Exception {
        Path root = Files.isRegularFile(Path.of("launcher/pom.xml")) ? Path.of(".") : Path.of("..");
        Path checker = root.resolve("plugins/src/test/java/com/zincoid/nullbot/plugin/PluginJarCheck.java");
        Path java = Path.of(System.getProperty("java.home"), "bin", "java");
        String classpath = location(Plugin.class) + File.pathSeparator + location(BotClient.class);
        Path output = dir.resolve("check.log");
        Process process = new ProcessBuilder(java.toString(), "-cp", classpath, checker.toString(),
                pluginJar(provider).toString(), "1.0")
                .redirectErrorStream(true)
                .redirectOutput(output.toFile())
                .start();
        if (!process.waitFor(Duration.ofSeconds(30))) {
            process.destroyForcibly();
            throw new AssertionError("Plugin JAR check timed out");
        }
        String log = Files.readString(output);
        assertThat(process.exitValue()).as("Plugin JAR check: %s", log).isEqualTo(expectedExit);
        return log;
    }

    private Path pluginJar(Class<? extends Plugin> provider) throws IOException {
        Path path = dir.resolve("plugin.jar");
        Manifest manifest = new Manifest();
        manifest.getMainAttributes().put(Attributes.Name.MANIFEST_VERSION, "1.0");
        manifest.getMainAttributes().put(Attributes.Name.IMPLEMENTATION_VERSION, "1.0");
        String entry = provider.getName().replace('.', '/') + ".class";
        try (
                var jar = new JarOutputStream(Files.newOutputStream(path), manifest);
                var bytes = provider.getResourceAsStream("/" + entry)
        ) {
            jar.putNextEntry(new JarEntry(entry));
            bytes.transferTo(jar);
            jar.putNextEntry(new JarEntry("META-INF/services/" + Plugin.class.getName()));
            jar.write(provider.getName().getBytes(StandardCharsets.UTF_8));
        }
        return path;
    }

    private static Path location(Class<?> type) throws URISyntaxException {
        return Path.of(type.getProtectionDomain().getCodeSource().getLocation().toURI());
    }

    public abstract static class AbstractPlugin implements Plugin {}

    public static final class ConcretePlugin implements Plugin {
        public ConcretePlugin() {
            throw new AssertionError("The build must not instantiate plugins");
        }

        @Override
        public String id() {
            return "fixture";
        }
    }
}
