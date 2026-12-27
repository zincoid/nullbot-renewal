package com.zincoid.nullbot.core.console.service;

import com.zincoid.nullbot.core.bot.cmd.dispatch.CmdRegistry;
import com.zincoid.nullbot.core.bot.plugin.loader.PluginContextFactory;
import com.zincoid.nullbot.core.bot.plugin.loader.PluginLoader;
import com.zincoid.nullbot.core.console.dto.PluginConfigView;
import com.zincoid.nullbot.core.console.dto.PluginDataResult;
import com.zincoid.nullbot.core.console.dto.PluginDataView;
import com.zincoid.nullbot.core.module.ai.tool.ToolRegistry;
import com.zincoid.nullbot.core.platform.configuration.PluginProperties;
import com.zincoid.nullbot.core.platform.exception.BotException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

@SpringBootTest
@ActiveProfiles("test")
class PluginDataServiceTests {

    private static final String JAR = "trial-1.0.jar";

    @TempDir
    private Path plugins;
    private PluginConfigService config;
    private PluginDataService data;

    @BeforeEach
    void setUp(@Autowired CmdRegistry commands, @Autowired ToolRegistry tools,
               @Autowired PluginContextFactory contexts) throws IOException {
        Files.writeString(plugins.resolve("plugin-ids.txt"), JAR + "=trial\n");
        PluginProperties properties = new PluginProperties();
        properties.setDir(plugins.toString());
        PluginLoader loader = new PluginLoader(commands, tools, properties, contexts);
        PluginDataPaths paths = new PluginDataPaths(loader);
        config = new PluginConfigService(paths);
        data = new PluginDataService(paths);
    }

    @Test
    void configAndFilesShareThePluginIdDirectoryAndPreserveRawText() throws IOException {
        assertThat(config.read(JAR)).isEqualTo(new PluginConfigView("", false));
        String content = "# 显示名称\r\nname = 示例\r\n";
        PluginConfigView expected = new PluginConfigView(content, true);

        assertThat(config.write(JAR, content)).isEqualTo(expected);
        assertThat(config.read(JAR)).isEqualTo(expected);
        Path file = data.file(JAR, "config.properties");
        assertThat(Files.isSameFile(file, plugins.resolve("trial/config.properties"))).isTrue();
        assertThat(Files.readString(file)).isEqualTo(content);
    }

    @Test
    void invalidPropertiesAndOversizedUtf8ContentLeaveThePreviousConfigIntact() {
        PluginConfigView original = config.write(JAR, "name=trial\n");
        for (String content : List.of("name=\\u00zz", "name=" + "字".repeat(90_000))) {
            BotException failure = assertThrows(BotException.class, () -> config.write(JAR, content));
            assertThat(failure.kind()).isEqualTo(BotException.Kind.INVALID);
            assertThat(config.read(JAR)).isEqualTo(original);
        }
    }

    @Test
    void uploadReportsIndividualResultsAndListsFoldersBeforeFiles() throws IOException {
        data.createFolder(JAR, null, "assets");
        data.createFolder(JAR, "assets", "images");
        PluginDataResult result = data.upload(JAR, "assets", List.of(
                upload("images", "conflict"), upload("b.txt", "second"), upload("a.txt", "first")));

        assertThat(result.items()).extracting(PluginDataResult.Item::ok).containsExactly(false, true, true);
        assertThat(result.items().getFirst().error()).isNotBlank();
        PluginDataView view = data.list(JAR, "assets");
        assertThat(view.path()).isEqualTo("assets");
        assertThat(view.entries()).extracting(PluginDataView.Entry::name)
                .containsExactly("images", "a.txt", "b.txt");
        assertThat(view.entries()).extracting(PluginDataView.Entry::type)
                .containsExactly("dir", "file", "file");
        assertThat(Files.readString(data.file(JAR, "assets/a.txt"))).isEqualTo("first");
    }

    @Test
    void bothViewsRequireAKnownPluginAndRejectMalformedPaths() {
        BotException noConfig = assertThrows(BotException.class, () -> config.read("unknown.jar"));
        BotException noFiles = assertThrows(BotException.class, () -> data.list("unknown.jar", ""));
        assertThat(noConfig.kind()).isEqualTo(BotException.Kind.NOT_FOUND);
        assertThat(noFiles.kind()).isEqualTo(BotException.Kind.NOT_FOUND);

        BotException invalid = assertThrows(BotException.class, () -> data.list(JAR, "assets//images"));
        assertThat(invalid.kind()).isEqualTo(BotException.Kind.INVALID);
    }

    @Test
    void deletingAFolderRemovesItsContentsButKeepsTheConfig() {
        PluginConfigView original = config.write(JAR, "name=trial\n");
        data.createFolder(JAR, "", "assets");
        data.upload(JAR, "assets", List.of(upload("file.txt", "payload")));

        PluginDataResult result = data.delete(JAR, "", List.of("assets"));

        assertThat(result.items()).containsExactly(new PluginDataResult.Item("assets", true, null));
        assertThat(data.list(JAR, null).entries()).extracting(PluginDataView.Entry::name)
                .containsExactly("config.properties");
        assertThat(config.read(JAR)).isEqualTo(original);
    }

    private static MockMultipartFile upload(String name, String content) {
        return new MockMultipartFile("files", name, "text/plain", content.getBytes(StandardCharsets.UTF_8));
    }
}
