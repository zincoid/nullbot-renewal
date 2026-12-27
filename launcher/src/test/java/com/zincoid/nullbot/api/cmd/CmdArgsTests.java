package com.zincoid.nullbot.api.cmd;

import com.zincoid.nullbot.api.exception.BotException;
import com.zincoid.nullbot.api.model.Language;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CmdArgsTests {

    @Test
    void optionsKeepTheirValuesAndLeaveNonOptionsInOrder() {
        var raw = List.of("first", "-n=3", "--name=a=b", "-v", "--flag", "-2", "--x", "-abc", "last");
        CmdArgs args = CmdArgs.of(raw);

        assertThat(args.getRaw()).isEqualTo(raw);
        assertThat(args.getOpt()).containsEntry("v", "true").containsEntry("flag", "true");
        assertThat(args.getOpt("name", "n")).isEqualTo("a=b");
        assertThat(args.optInt("number", "n")).isEqualTo(3);
        assertThat(args.getPos()).containsExactly("first", "-2", "--x", "-abc", "last");
        assertThat(args.peek()).isEqualTo("first");
        assertThat(args.next()).isEqualTo("first");
        assertThat(args.nextInt()).isEqualTo(-2);
        assertThat(args.rest(3)).isEqualTo("-abc last");
        assertThat(args.getCursor()).isEqualTo(2);
        assertThat(args.rest()).isEqualTo("--x -abc last");
        assertThat(args.next("fallback")).isEqualTo("fallback");
    }

    @Test
    void resolvingPlaceholdersReparsesTheOriginalArgumentsAndKeepsTheLanguage() {
        CmdArgs args = CmdArgs.of(List.of("{user}", "--count={count}"), Language.EN);
        assertThat(args.next()).isEqualTo("{user}");

        CmdArgs resolved = args.resolve(Map.of("user", "Alice", "count", "12"));

        assertThat(resolved.getLanguage()).isEqualTo(Language.EN);
        assertThat(resolved.next()).isEqualTo("Alice");
        assertThat(resolved.optLong("count", "c")).isEqualTo(12);
        assertThat(args.hasNext()).isFalse();
    }

    @Test
    void missingAndMalformedValuesReportLocalizedWarnings() {
        CmdArgs zh = CmdArgs.of(List.of());
        CmdArgs en = CmdArgs.of(List.of("bad"), Language.EN);
        assertThatThrownBy(zh::next).isInstanceOf(CmdException.class).hasMessage("缺少参数");
        assertThatThrownBy(() -> zh.getOpt("size", null)).hasMessage("缺少选项：--size");
        assertThatThrownBy(() -> en.getOpt("size", "s")).hasMessage("Missing option: --size / -s");
        assertThatThrownBy(en::nextInt).isInstanceOfSatisfying(CmdException.class, error -> {
            assertThat(error.kind()).isEqualTo(CmdException.Kind.WARN);
            assertThat(error.getMessage()).isEqualTo("Malformed argument");
        });
    }

    @Test
    void invalidOptionDeclarationsAreRejected() {
        CmdArgs args = CmdArgs.of(List.of());
        assertThatThrownBy(() -> args.hasOpt("x", null)).isInstanceOf(BotException.class);
        assertThatThrownBy(() -> args.hasOpt("name", "ab")).isInstanceOf(BotException.class);
        assertThatThrownBy(() -> args.hasOpt("name", "1")).isInstanceOf(BotException.class);
    }
}
