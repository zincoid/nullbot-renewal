package com.zincoid.nullbot.api;

import com.zincoid.nullbot.api.exception.BotException.Kind;
import com.zincoid.nullbot.api.exception.BotException;
import com.zincoid.nullbot.api.i18n.LocalizedText;
import com.zincoid.nullbot.api.model.Access;
import com.zincoid.nullbot.api.model.BizType;
import com.zincoid.nullbot.api.model.Effort;
import com.zincoid.nullbot.api.model.Language;
import com.zincoid.nullbot.api.util.AtomicFiles;
import com.zincoid.nullbot.api.util.JsonUtils;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.fail;

class ApiContractTests {

    @Test
    void pluginDurationsKeepInclusiveBoundsAndUseFallbackForInvalidInput(@TempDir Path dir) throws IOException {
        Files.writeString(dir.resolve("config.properties"), """
                short=29
                min=30
                max=120
                long=121
                large=3000000000
                overflow=9223372036854775808
                invalid=2m
                blank=
                """);
        var config = PluginConfigProperties.load(dir);
        Duration fallback = Duration.ofSeconds(60);
        assertThat(config.getDurationSeconds("min", fallback, 30, 120)).isEqualTo(Duration.ofSeconds(30));
        assertThat(config.getDurationSeconds("max", fallback, 30, 120)).isEqualTo(Duration.ofSeconds(120));
        assertThat(config.getDurationSeconds("large", fallback, 30, Long.MAX_VALUE))
                .isEqualTo(Duration.ofSeconds(3_000_000_000L));
        for (String key : new String[]{"short", "long", "overflow", "invalid", "blank", "absent"}) {
            assertThat(config.getDurationSeconds(key, fallback, 30, 120)).as(key).isEqualTo(fallback);
        }
    }

    @Test
    void exceptionFactoriesDistinguishFailureKinds() {
        assertThat(BotException.invalid("input").kind()).isEqualTo(Kind.INVALID);
        assertThat(BotException.notFound("file").kind()).isEqualTo(Kind.NOT_FOUND);
        assertThat(BotException.conflict("name").kind()).isEqualTo(Kind.CONFLICT);
        assertThat(BotException.unavailable("service").kind()).isEqualTo(Kind.UNAVAILABLE);
        assertThat(BotException.external("request").kind()).isEqualTo(Kind.EXTERNAL);
        assertThat(BotException.internal("state").kind()).isEqualTo(Kind.INTERNAL);
    }

    @Test
    void jsonIgnoresUnknownFields() {
        record Args(String text) {}

        String json = """
                {"text":"你好","extra":true}
                """;
        assertThat(JsonUtils.parse(json, Args.class)).isEqualTo(new Args("你好"));
    }

    @Test
    void malformedJsonIsInvalidInputAndRetainsTheCause() {
        assertThatThrownBy(() -> JsonUtils.parse("{", Object.class))
                .isInstanceOfSatisfying(BotException.class, error -> {
                    assertThat(error.kind()).isEqualTo(Kind.INVALID);
                    assertThat(error.getCause()).isInstanceOf(IOException.class);
                });
    }

    @Test
    void enumLabelsIgnoreCaseAndSurroundingWhitespace() {
        assertThat(Access.RESTRICTED.getLabel()).isEqualTo("restricted");
        assertThat(BizType.fromLabel(" MeMe ")).isEqualTo(BizType.MEME);
        assertThat(Effort.fromLabel(" XHigh ")).isEqualTo(Effort.XHIGH);
        assertThat(Language.fromLabel(" EN ")).isEqualTo(Language.EN);
        assertThat(Language.fromLabel("unknown")).isNull();
    }

    @Test
    void localizedTextSelectsAndFormatsTheTemplate() {
        LocalizedText text = new LocalizedText() {
            @Override
            public String getZh() {
                return "得分 %.1f";
            }

            @Override
            public String getEn() {
                return "Score %.1f";
            }
        };

        assertThat(text.of(Language.AUTO)).isEqualTo(text.getZh());
        assertThat(text.of(null)).isEqualTo(text.getZh());
        assertThat(text.of(Language.ZH, 2.5)).isEqualTo("得分 2.5");
        assertThat(text.of(Language.EN, 2.5)).isEqualTo("Score 2.5");
    }

    @Test
    void writeCreatesParentsAndCopyReplacesTheTarget(@TempDir Path dir) throws IOException {
        Path target = dir.resolve("data/settings.txt");
        AtomicFiles.write(target, temp -> Files.writeString(temp, "original"));
        assertThat(target).hasContent("original");

        AtomicFiles.copy(new ByteArrayInputStream("updated".getBytes(StandardCharsets.UTF_8)), target);

        assertThat(target).hasContent("updated");
    }

    @Test
    void filesystemRootIsAnInvalidWriteTarget(@TempDir Path dir) {
        assertThatThrownBy(() -> AtomicFiles.write(dir.getRoot(), _ -> fail("Writer must not run")))
                .isInstanceOfSatisfying(BotException.class,
                        e -> assertThat(e.kind()).isEqualTo(Kind.INVALID));
    }

    @Test
    void failedWritePreservesTheTargetAndRemovesTheTemporaryFile(@TempDir Path dir) throws IOException {
        Path target = Files.writeString(dir.resolve("settings.txt"), "original");
        IOException failure = new IOException("Interrupted write");

        assertThatThrownBy(() -> AtomicFiles.write(target, temp -> {
            Files.writeString(temp, "partial");
            throw failure;
        })).isSameAs(failure);

        assertThat(target).hasContent("original");
        try (var files = Files.list(dir)) {
            assertThat(files).containsExactly(target);
        }
    }

    @Test
    void moveNewRejectsAnExistingTargetWithoutChangingEitherFile(@TempDir Path dir) throws IOException {
        Path source = Files.writeString(dir.resolve("upload.tmp"), "new");
        Path target = Files.writeString(dir.resolve("plugin.jar"), "installed");

        assertThatThrownBy(() -> AtomicFiles.moveNew(source, target))
                .isInstanceOf(FileAlreadyExistsException.class);
        assertThat(source).hasContent("new");
        assertThat(target).hasContent("installed");
    }
}
