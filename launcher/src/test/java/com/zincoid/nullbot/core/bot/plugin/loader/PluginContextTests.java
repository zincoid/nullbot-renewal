package com.zincoid.nullbot.core.bot.plugin.loader;

import com.sun.net.httpserver.HttpServer;
import com.zincoid.nullbot.api.PluginContext;
import com.zincoid.nullbot.api.exception.BotException;
import com.zincoid.nullbot.api.exception.BotException.Kind;
import com.zincoid.nullbot.api.model.Access;
import com.zincoid.nullbot.api.model.BizType;
import com.zincoid.nullbot.api.model.FileInfo;
import com.zincoid.nullbot.api.model.GroupSettings;
import com.zincoid.nullbot.api.model.QuoteInfo;
import com.zincoid.nullbot.api.model.UserSettings;
import com.zincoid.nullbot.api.service.ConfigOperations;
import com.zincoid.nullbot.api.service.FileOperations;
import com.zincoid.nullbot.api.service.QuoteOperations;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.transaction.TestTransaction;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.format.DateTimeFormatter;
import java.util.jar.JarOutputStream;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class PluginContextTests {

    private PluginContext context;

    @BeforeEach
    void createContext(@Autowired PluginContextFactory factory, @TempDir Path temp) throws IOException {
        Path jar = temp.resolve("test.jar");
        new JarOutputStream(Files.newOutputStream(jar)).close();
        context = factory.create(temp, getClass().getClassLoader(), jar);
    }

    @Test
    void pluginsSeeOnlyExplicitlyEnabledGroupFeatures() {
        var groups = context.groups();
        var users = context.users();
        String id = "001";
        assertThat(groups.isCmdEnabled(id)).isFalse();
        assertThat(groups.isAiChatEnabled(id)).isFalse();
        groups.register(id, "Room");
        users.register(id, "Alice");
        assertThat(groups.getAccess(id)).isEqualTo(Access.NORMAL);
        assertThat(users.getAccess(id)).isEqualTo(Access.NORMAL);
        groups.updatePermissions(id, Access.MANAGER, true, null);
        assertThat(groups.isCmdEnabled(id)).isTrue();
        assertThat(groups.isAiChatEnabled(id)).isFalse();
        assertThat(users.isPrivateCmdEnabled(id)).isFalse();
        groups.delete(id);
        assertThat(groups.isCmdEnabled(id)).isFalse();
        assertThat(users.find(id).name()).isEqualTo("Alice");
    }

    @Test
    void pluginsCanUpdateGroupAndPrivateSettingsForTheSameId() {
        String id = "plugin-owner";
        context.groupSettings().update(GroupSettings.builder(id).limitInterval(3).aiChatFrequency(0.5).build());
        context.userSettings().update(UserSettings.builder(id).privateAiPrompt("user").build());
        context.groupSettings().update(GroupSettings.builder(id).aiChatFrequency(0.0).build());
        context.userSettings().update(UserSettings.builder(id).privateAiInjectionGuardEnabled(false).build());

        GroupSettings group = context.groupSettings().get(id);
        UserSettings user = context.userSettings().get(id);
        assertThat(group.limitInterval()).isEqualTo(3);
        assertThat(group.aiChatFrequency()).isZero();
        assertThat(user.privateAiPrompt()).isEqualTo("user");
        assertThat(user.privateAiInjectionGuardEnabled()).isFalse();
    }

    @Test
    void configDistinguishesStoredAndEffectiveValues() {
        ConfigOperations config = context.config();
        String key = "cmd_prefix";
        config.update(key, "!!");
        assertThat(config.getString("CMD_PREFIX")).isEqualTo("!!");
        assertThat(config.get("CmD_Prefix").description()).isEqualTo("Command prefix");
        assertThat(config.get(key).value()).isEqualTo("!!");
        assertThat(config.get(key).toString()).doesNotContain("!!");

        config.update(key, null);
        assertThat(config.get(key).value()).isNull();
        assertThat(config.getString(key)).isEqualTo("#");

        config.update(key, "");
        assertThat(config.get(key).value()).isEmpty();
        assertThat(config.getString(key)).isEmpty();

        config.delete(key);
        assertThat(config.get(key)).isNull();
        assertThat(config.getString(key)).isEqualTo("#");
        expect(Kind.NOT_FOUND, () -> config.update(key, "?"));
        expect(Kind.NOT_FOUND, () -> config.delete(key));
    }

    @Test
    void configChecksKeysAndValidatesValuesBeforeWriting() {
        ConfigOperations config = context.config();
        expect(Kind.INVALID, () -> config.getString(" "));
        expect(Kind.NOT_FOUND, () -> config.getString("undefined_key"));
        config.update("default_language", " En ");
        assertThat(config.getString("default_language")).isEqualTo("en");
        expect(Kind.INVALID, () -> config.update("default_language", "auto"));
        assertThat(config.getString("default_language")).isEqualTo("en");

        String key = "message_history_max_length";
        config.update(key, "17");
        expect(Kind.INVALID, () -> config.update(key, "0"));
        expect(Kind.INVALID, () -> config.update(key, "many"));
        assertThat(config.getInt(key)).isEqualTo(17);
        expect(Kind.INVALID, () -> config.getInt("default_language"));
    }

    @Test
    void quotesSupportLookupRandomSelectionAndFormatting() {
        QuoteOperations quotes = context.quotes();
        assertThat(quotes.random()).isNull();
        QuoteInfo first = quotes.add("author-1", "Alice", "First\nline");
        assertThat(quotes.random().id()).isEqualTo(first.id());
        QuoteInfo second = quotes.add("author-2", "Bob", "Another");
        assertThat(quotes.find(first.id()).text()).isEqualTo("First\nline");
        assertThat(quotes.random("author-1").id()).isEqualTo(first.id());
        assertThat(quotes.random("other")).isNull();
        assertThat(quotes.page("author-", 1, 10).items())
                .extracting(QuoteInfo::id).containsExactly(second.id(), first.id());
        assertThat(quotes.page(" Alice ", 1, 10).total()).isOne();
        assertThat(quotes.page("Another", 1, 10).total()).isOne();

        String time = first.time().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"));
        String text = quotes.format(first);
        assertThat(text).isEqualTo("[%s][No.%d]\nFirst\nline\n\t—— Alice(author-1)", time, first.id());
        assertThat(quotes.isFormatted(text)).isTrue();
        assertThat(quotes.isFormatted(first.text())).isFalse();

        quotes.delete(first.id());
        assertThat(quotes.find(first.id())).isNull();
        assertThat(quotes.random("author-1")).isNull();
        expect(Kind.NOT_FOUND, () -> quotes.delete(first.id()));
        expect(Kind.INVALID, () -> quotes.random(" "));
        expect(Kind.INVALID, () -> quotes.add("author-1", "Alice", " "));
    }

    @Test
    void savingLeavesTheStreamOpenAndMetadataChangesPreserveContent() throws IOException {
        FileOperations files = context.files();
        byte[] bytes = "GIF89a-beyond-the-header".getBytes(UTF_8);
        var input = new ByteArrayInputStream(bytes) {
            boolean closed;

            @Override
            public void close() {
                closed = true;
            }
        };
        FileInfo saved = files.save("user", BizType.IMAGE, "photo.txt", input, "sample");
        Path path = files.path(saved);
        try (input) {
            assertThat(input.closed).isFalse();
            assertThat(saved.original()).isEqualTo("photo.gif");
            assertThat(saved.size()).isEqualTo(bytes.length);
            assertThat(files.uri(saved)).isEqualTo(path.toAbsolutePath().normalize().toUri().toString());
            assertThat(files.read(files.find(saved.id()))).isEqualTo(bytes);
            assertThat(files.search(BizType.IMAGE, " sample ", 1))
                    .extracting(FileInfo::id).containsExactly(saved.id());
            assertThat(files.search(BizType.AUDIO, "photo", 10)).isEmpty();
            assertThat(files.random(BizType.IMAGE).id()).isEqualTo(saved.id());
            assertThat(files.random(BizType.VIDEO)).isNull();

            FileInfo updated = files.update(saved.id(), "edited.gif", null);
            assertThat(updated.description()).isNull();
            assertThat(updated.original()).isEqualTo("edited.gif");
            assertThat(files.path(updated)).isEqualTo(path);
            assertThat(files.read(updated)).isEqualTo(bytes);
            assertThat(files.page(null, "edited", 0, 200).map(FileInfo::id).items()).containsExactly(saved.id());
            expect(Kind.INVALID, () -> files.update(saved.id(), " ", "bad"));

            files.delete(saved.id());
            assertThat(files.find(saved.id())).isNull();
            assertThat(path).exists();
            TestTransaction.flagForCommit();
            TestTransaction.end();
            assertThat(path).doesNotExist();
            assertThat(files.find(saved.id())).isNull();
            expect(Kind.NOT_FOUND, () -> files.delete(saved.id()));
            expect(Kind.NOT_FOUND, () -> files.update(saved.id(), "missing", null));
        } finally {
            Files.deleteIfExists(path);
        }
    }

    @Test
    void urlSavesUseTheSameStorageAndRejectFailedDownloads() throws IOException {
        FileOperations files = context.files();
        byte[] body = "ID3-test".getBytes(UTF_8);
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/audio", exchange -> {
            try (exchange) {
                exchange.sendResponseHeaders(200, body.length);
                exchange.getResponseBody().write(body);
            }
        });
        server.start();
        String base = "http://127.0.0.1:" + server.getAddress().getPort();
        try {
            expect(Kind.EXTERNAL, () -> files.saveFromUrl("user", BizType.AUDIO, base + "/missing", "missing"));
            assertThat(files.page(BizType.AUDIO, null, 1, 10).total()).isZero();
            FileInfo audio = files.saveFromUrl("user", BizType.AUDIO, base + "/audio", null);
            try {
                assertThat(audio.original()).isEqualTo("unnamed.mp3");
                assertThat(files.read(audio)).isEqualTo(body);
            } finally {
                files.delete(audio.id());
            }
        } finally {
            server.stop(0);
        }
    }

    @Test
    void fileAccessRequiresAFlatStorageName() {
        FileInfo invalid = new FileInfo(1L, "user", "name", "../other", null, 0L, BizType.IMAGE, null);
        expect(Kind.INVALID, () -> context.files().path(invalid));
        expect(Kind.INVALID, () -> context.files().read(invalid));
        expect(Kind.INVALID, () -> context.files().uri(invalid));
    }

    private static void expect(Kind kind, Runnable action) {
        assertThatThrownBy(action::run).isInstanceOfSatisfying(BotException.class,
                error -> assertThat(error.kind()).isEqualTo(kind));
    }
}
