package com.zincoid.nullbot.core.bot.plugin.loader;

import com.zincoid.nullbot.api.Plugin;
import com.zincoid.nullbot.api.PluginContext;
import com.zincoid.nullbot.api.ai.tool.Tool;
import com.zincoid.nullbot.api.ai.tool.ToolDefinition;
import com.zincoid.nullbot.api.ai.tool.ToolHost;
import com.zincoid.nullbot.api.ai.tool.ToolResult;
import com.zincoid.nullbot.api.cmd.Cmd;
import com.zincoid.nullbot.api.cmd.CmdMapping;
import com.zincoid.nullbot.api.exception.BotException;
import com.zincoid.nullbot.api.model.Effort;
import com.zincoid.nullbot.api.model.GroupSettings;
import com.zincoid.nullbot.api.model.UserSettings;
import com.zincoid.nullbot.core.bot.cmd.dispatch.CmdRegistry;
import com.zincoid.nullbot.core.module.ai.tool.ToolRegistry;
import com.zincoid.nullbot.core.module.setting.GroupSettingService;
import com.zincoid.nullbot.core.module.setting.UserSettingService;
import com.zincoid.nullbot.core.platform.configuration.CmdProperties;
import com.zincoid.nullbot.core.platform.configuration.PluginProperties;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
class PluginLoaderTests {

    private final CmdRegistry commands = new CmdRegistry(new CmdProperties(), List.of());
    private final ToolRegistry tools = new ToolRegistry(List.of());
    private final PluginProperties properties = new PluginProperties();

    @TempDir
    private Path dir;
    private PluginLoader loader;

    @BeforeEach
    void setUp(@Autowired PluginContextFactory contexts) {
        properties.setDir(dir.toString());
        loader = new PluginLoader(commands, tools, properties, contexts);
        loader.load();
    }

    @AfterEach
    void unload() {
        loader.unload();
    }

    @Test
    void reloadingReplacesContributionsAndDeletionKeepsData() throws IOException {
        PluginStatus status = install("trial.jar", TrialPlugin.class);
        assertThat(status.state()).isEqualTo(PluginStatus.State.LOADED);
        assertThat(status.cmds()).containsExactly("Trial");
        assertThat(status.tools()).containsExactly("trial");
        Cmd first = commands.get("trial");
        assertThat(first).isNotNull().isSameAs(commands.get("alias"));
        assertThat(tools.get("trial")).isNotNull();

        loader.reloadAll();
        assertThat(commands.get("trial")).isSameAs(first);
        loader.reload("trial.jar");
        assertThat(commands.get("trial")).isNotSameAs(first);
        assertThat(loader.loaded()).containsExactly(status);

        assertThat(loader.delete("trial.jar")).isTrue();
        assertThat(loader.delete("trial.jar")).isFalse();
        assertThat(commands.getNames()).isEmpty();
        assertThat(tools.getDefinitions()).isEmpty();
        assertThat(dir.resolve("trial/lifecycle.txt")).hasContent("start stop start stop");
        assertNoTempFiles();
    }

    @Test
    @Transactional
    void pluginUpdatesRefreshBothSettingsCaches(
            @Autowired GroupSettingService groups, @Autowired UserSettingService users) throws IOException {
        String id = "plugin-settings";
        assertThat(groups.get(id).limitEnabled()).isTrue();
        assertThat(users.get(id).privateAiEffort()).isEqualTo(Effort.HIGH);

        PluginStatus status = install("settings.jar", SettingsPlugin.class);

        assertThat(status.state()).as("Plugin startup error: %s", status.error())
                .isEqualTo(PluginStatus.State.LOADED);
        assertThat(groups.get(id).limitEnabled()).isFalse();
        assertThat(groups.get(id).limitCapacity()).isEqualTo(5);
        assertThat(users.get(id).privateAiEffort()).isEqualTo(Effort.LOW);
        assertThat(users.get(id).privateAiInjectionGuardEnabled()).isTrue();
    }

    @Test
    void listingUsesTheDefinitionsObservedAtRegistration() throws IOException {
        PluginStatus status = install("trial.jar", TrialPlugin.class);
        assertThat(loader.loaded()).containsExactly(status);
        assertThat(loader.list()).containsExactly(status);
        assertThat(((TrialTool) tools.get("trial")).definitionCalls).isOne();
    }

    @Test
    void disabledStateAndDataDirectorySurviveRestart(@Autowired PluginContextFactory contexts) throws IOException {
        install("trial.jar", TrialPlugin.class);
        loader.disable("trial.jar");
        loader = new PluginLoader(commands, tools, properties, contexts);
        loader.load();

        assertThat(loader.dataDir("trial.jar")).contains(dir.resolve("trial"));
        assertThat(loader.list()).extracting(PluginStatus::state).containsExactly(PluginStatus.State.DISABLED);
        assertThat(commands.getNames()).isEmpty();
        loader.enable("trial.jar");
        assertThat(commands.getNames()).containsExactly("Trial");
        assertThatThrownBy(() -> install("trial.jar", TrialPlugin.class)).isInstanceOf(BotException.class);
        assertThat(loader.loaded()).hasSize(1);
    }

    @Test
    void toolConflictRollsBackCommandsAndStopsTheStartedPlugin() throws IOException {
        Tool existing = new TrialTool();
        assertThat(tools.register(List.of(existing))).containsExactly("trial");

        PluginStatus status = install("trial.jar", TrialPlugin.class);

        assertThat(status.state()).isEqualTo(PluginStatus.State.FAILED);
        assertThat(status.error()).contains("Tool name conflict");
        assertThat(commands.getNames()).isEmpty();
        assertThat(tools.get("trial")).isSameAs(existing);
        assertThat(dir.resolve("trial.jar")).isRegularFile();
        assertThat(dir.resolve("trial/lifecycle.txt")).hasContent("start stop");
        assertNoTempFiles();
    }

    @Test
    void rejectsMissingMultipleAndIncompatibleProvidersBeforeStartup() throws IOException {
        assertThat(install("missing.jar").error()).contains("provider missing");
        assertThat(install("multiple.jar", TrialPlugin.class, FuturePlugin.class).error())
                .contains("Multiple plugin providers");
        assertThat(install("future.jar", FuturePlugin.class).error()).contains("Unsupported apiVersion");
        assertThat(loader.loaded()).isEmpty();
        assertThat(dir.resolve("trial")).doesNotExist();
        assertNoTempFiles();
    }

    @Test
    void duplicateIdKeepsTheOriginalCommandsAndTools() throws IOException {
        PluginStatus original = install("trial.jar", TrialPlugin.class);
        Cmd command = commands.get("trial");
        Tool tool = tools.get("trial");

        PluginStatus duplicate = install("duplicate.jar", TrialPlugin.class);

        assertThat(duplicate.state()).isEqualTo(PluginStatus.State.FAILED);
        assertThat(duplicate.error()).contains("Duplicate plugin id: trial");
        assertThat(loader.loaded()).containsExactly(original);
        assertThat(commands.get("trial")).isSameAs(command);
        assertThat(tools.get("trial")).isSameAs(tool);
        assertThat(dir.resolve("trial/lifecycle.txt")).hasContent("start");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "com/zincoid/nullbot/api/Plugin.class",
            "com/zincoid/nullbot/spi/port/BotClient.class",
            "com/zincoid/nullbot/core/bot/plugin/loader/PluginLoader.class",
            "META-INF/versions/25/com/zincoid/nullbot/api/Plugin.class"
    })
    void rejectsBundledHostClassesBeforeProviderLookup(String entry) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (JarOutputStream jar = new JarOutputStream(bytes)) {
            jar.putNextEntry(new JarEntry(entry));
        }

        PluginStatus status = loader.install("bundled.jar", new ByteArrayInputStream(bytes.toByteArray()));

        assertThat(status.state()).isEqualTo(PluginStatus.State.FAILED);
        assertThat(status.error()).contains("Plugin bundles host API", entry);
        assertNoTempFiles();
    }

    @Test
    void failedStartDoesNotInvokeStop() throws IOException {
        assertThat(install("broken.jar", BrokenPlugin.class).state()).isEqualTo(PluginStatus.State.FAILED);
        assertThat(dir.resolve("trial/lifecycle.txt")).hasContent("start");
        assertNoTempFiles();
    }

    @Test
    void scanUsesTheSameJarNamesAsInstallAndManagement() throws IOException {
        Files.write(dir.resolve("bad name.jar"), jar(TrialPlugin.class));
        loader.reloadAll();
        assertThat(loader.list()).isEmpty();
        assertThat(commands.getNames()).isEmpty();
    }

    private void assertNoTempFiles() throws IOException {
        try (var paths = Files.list(dir)) {
            assertThat(paths).noneMatch(path -> path.toString().endsWith(".tmp"));
        }
    }

    private PluginStatus install(String name, Class<?>... providers) throws IOException {
        return loader.install(name, new ByteArrayInputStream(jar(providers)));
    }

    private static byte[] jar(Class<?>... providers) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (JarOutputStream jar = new JarOutputStream(bytes)) {
            jar.putNextEntry(new JarEntry("META-INF/services/" + Plugin.class.getName()));
            for (Class<?> provider : providers)
                jar.write((provider.getName() + "\n").getBytes(StandardCharsets.UTF_8));
            jar.closeEntry();
        }
        return bytes.toByteArray();
    }

    public static class TrialPlugin implements Plugin {

        private Path lifecycle;

        @Override
        public String id() {
            return "trial";
        }

        @Override
        public void start(PluginContext context) {
            lifecycle = context.dataDir().resolve("lifecycle.txt");
            record("start");
        }

        @Override
        public void stop() {
            record("stop");
        }

        private void record(String event) {
            try {
                String previous = Files.exists(lifecycle) ? Files.readString(lifecycle) + " " : "";
                Files.writeString(lifecycle, previous + event);
            } catch (IOException e) {
                throw new IllegalStateException(e);
            }
        }

        @Override
        public List<Cmd> cmds() {
            return List.of(new TrialCmd());
        }

        @Override
        public List<Tool> tools() {
            return List.of(new TrialTool());
        }
    }

    public static class SettingsPlugin implements Plugin {
        @Override
        public String id() {
            return "settings";
        }

        @Override
        public void start(PluginContext context) {
            String id = "plugin-settings";
            context.groupSettings().update(GroupSettings.builder(id).limitEnabled(false).build());
            context.userSettings().update(UserSettings.builder(id).privateAiEffort(Effort.LOW).build());
        }
    }

    public static class FuturePlugin extends TrialPlugin {
        @Override
        public String apiVersion() {
            return "2.1";
        }
    }

    public static class BrokenPlugin extends TrialPlugin {
        @Override
        public void start(PluginContext context) {
            super.start(context);
            throw new IllegalStateException("Start failed");
        }
    }

    @CmdMapping({"Trial", "alias"})
    private static class TrialCmd implements Cmd {
    }

    private static class TrialTool implements Tool {

        private int definitionCalls;

        @Override
        public ToolDefinition definition() {
            definitionCalls++;
            return ToolDefinition.builder("trial", "Trial tool").build();
        }

        @Override
        public ToolResult run(ToolHost host, String json) {
            return ToolResult.success("Trial");
        }
    }
}
