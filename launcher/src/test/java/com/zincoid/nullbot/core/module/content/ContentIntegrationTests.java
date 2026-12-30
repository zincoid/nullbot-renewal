package com.zincoid.nullbot.core.module.content;

import com.zincoid.nullbot.api.exception.BotException;
import com.zincoid.nullbot.api.model.BizType;
import com.zincoid.nullbot.api.model.FileInfo;
import com.zincoid.nullbot.api.model.QuoteInfo;
import com.zincoid.nullbot.api.service.FileOperations;
import com.zincoid.nullbot.api.service.QuoteOperations;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayInputStream;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class ContentIntegrationTests {

    @Autowired
    private FileOperations files;
    @Autowired
    private QuoteOperations quotes;

    @Test
    void fileSearchAndSamplingUseTheRequestedType() {
        byte[] bytes = {1, 2, 3};
        var image = files.save("u", BizType.IMAGE, "sun.png", new ByteArrayInputStream(bytes), "sunrise");
        var audio = files.save("u", BizType.AUDIO, "sun.mp3", new ByteArrayInputStream(bytes), null);

        assertThat(files.read(files.find(image.id()))).isEqualTo(bytes);
        assertThat(files.random(BizType.IMAGE).id()).isEqualTo(image.id());
        assertThat(files.search(BizType.IMAGE, " rise ", 0)).extracting(FileInfo::id).containsExactly(image.id());
        var result = files.page(null, "sun", 1, 1);
        assertThat(result.total()).isEqualTo(2);
        assertThat(result.items()).extracting(FileInfo::id).containsExactly(audio.id());

        var renamed = files.update(image.id(), "day.png", null);
        assertThat(renamed.original()).isEqualTo("day.png");
        assertThat(renamed.description()).isNull();
        assertThat(files.search(BizType.IMAGE, "sun", 10)).isEmpty();
        assertThat(files.path(renamed)).exists();
        files.delete(image.id());
        files.delete(audio.id());
        assertThat(files.path(renamed)).exists();
        assertThat(files.find(image.id())).isNull();
        assertThat(files.random(BizType.IMAGE)).isNull();
        assertThatThrownBy(() -> files.delete(image.id())).isInstanceOf(BotException.class);
    }

    @Test
    void fileMetadataUsesTheFinalDisplayNameAndRequiresAPlatformSource() {
        String user = "u".repeat(64);
        String base = "名".repeat(252);
        String description = "d".repeat(256);
        byte[] png = {(byte) 0x89, 'P', 'N', 'G'};
        var first = files.save(user, BizType.IMAGE, base, new ByteArrayInputStream(png), description);
        var second = files.save(user, BizType.IMAGE, base, new ByteArrayInputStream(png), null);
        assertThat(first.original()).isEqualTo(base + ".png");
        assertThat(first.createdAt().getNano() % 1_000_000).isZero();
        assertThat(files.find(first.id())).isEqualTo(first);
        assertThat(second.original()).isEqualTo(first.original());
        assertThat(second.stored()).isNotEqualTo(first.stored());

        var renamed = files.update(first.id(), description, description);
        assertThat(renamed.stored()).isEqualTo(first.stored());
        assertThat(files.read(renamed)).isEqualTo(png);
        String longValue = description + "x";
        assertThatThrownBy(() -> files.update(first.id(), longValue, null)).isInstanceOf(BotException.class);
        assertThatThrownBy(() -> files.update(first.id(), base, longValue)).isInstanceOf(BotException.class);
        assertThat(files.find(first.id())).isEqualTo(renamed);
        assertThatThrownBy(() -> files.save(user, BizType.IMAGE, base, new ByteArrayInputStream(png), longValue))
                .isInstanceOf(BotException.class);
        assertThatThrownBy(() -> files.save(user + "x", BizType.IMAGE, base, new ByteArrayInputStream(png), null))
                .isInstanceOf(BotException.class);
        assertThatThrownBy(() -> files.save(null, BizType.IMAGE, base, new ByteArrayInputStream(png), null))
                .isInstanceOf(BotException.class);
        assertThat(files.page(null, null, 1, 10).total()).isEqualTo(2);
    }

    @Test
    void quotesKeepWhitespaceAndAcceptFullUtf8TextWithoutTruncation() {
        String author = "0".repeat(64);
        String name = "林".repeat(256);
        String exact = "好".repeat(21_845);
        for (String text : List.of("𠮷".repeat(1000), "🌿".repeat(1001), "  first\nsecond  ", exact)) {
            var saved = quotes.add(author, name, text);
            assertThat(saved.time().getNano() % 1_000_000).isZero();
            assertThat(quotes.find(saved.id())).isEqualTo(saved);
            assertThat(saved.text()).isEqualTo(text);
        }
        assertThatThrownBy(() -> quotes.add(author, name, exact + "x")).isInstanceOf(BotException.class);
        assertThatThrownBy(() -> quotes.add(author, name + "x", "ok")).isInstanceOf(BotException.class);
        assertThatThrownBy(() -> quotes.add(author + "x", name, "ok")).isInstanceOf(BotException.class);
        assertThatThrownBy(() -> quotes.add(" ", name, "ok")).isInstanceOf(BotException.class);
        assertThatThrownBy(() -> quotes.add(author, null, "ok")).isInstanceOf(BotException.class);
        assertThat(quotes.page(null, 1, 10).total()).isEqualTo(4);
    }

    @Test
    void quotesKeepTheirAuthorAndFormatAcrossQueries() {
        var first = quotes.add("u1", "Alice", "first line\nsecond line");
        var second = quotes.add("u2", "Bob", "second quote");

        assertThat(quotes.random("u1").id()).isEqualTo(first.id());
        assertThat(quotes.random().id()).isIn(first.id(), second.id());
        assertThat(quotes.random("absent")).isNull();
        assertThat(quotes.page(" Alice ", 1, 10).items()).extracting(QuoteInfo::id).containsExactly(first.id());
        var page = quotes.page("second", 2, 1);
        assertThat(page.total()).isEqualTo(2);
        assertThat(page.items()).extracting(QuoteInfo::id).containsExactly(first.id());
        String formatted = quotes.format(quotes.find(first.id()));
        assertThat(formatted).contains(first.text(), "Alice(u1)");
        assertThat(quotes.isFormatted(formatted)).isTrue();
        assertThat(quotes.isFormatted(first.text())).isFalse();

        quotes.delete(first.id());
        assertThat(quotes.find(first.id())).isNull();
        assertThat(quotes.random("u1")).isNull();
        assertThatThrownBy(() -> quotes.delete(first.id())).isInstanceOf(BotException.class);
    }
}
