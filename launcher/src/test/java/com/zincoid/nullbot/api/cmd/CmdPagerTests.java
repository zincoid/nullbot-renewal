package com.zincoid.nullbot.api.cmd;

import com.zincoid.nullbot.api.input.InputMode;
import com.zincoid.nullbot.api.model.Language;
import com.zincoid.nullbot.core.bot.input.InputManager;
import com.zincoid.nullbot.spi.event.PrivateMsgEvent;
import com.zincoid.nullbot.spi.model.MsgContent;
import com.zincoid.nullbot.spi.port.BotClient;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

class CmdPagerTests {

    private final ExecutorService workers = Executors.newVirtualThreadPerTaskExecutor();
    private final InputManager inputs = new InputManager();
    private final List<String> replies = new ArrayList<>();
    private final BotClient client = new BotClient() {
        @Override
        public String sendPrivateMsg(String userId, MsgContent content) {
            replies.add(content.text());
            return "reply";
        }
    };
    private final CmdContext ctx = new CmdContext(
            client, inputs, message("start"), new Cmd() {}, List.of(), Language.EN, true);

    @AfterEach
    void close() {
        workers.shutdownNow();
        workers.close();
    }

    @Test
    void pagesUseAbsoluteSelectionAndRespectNavigationBoundaries() throws Exception {
        List<String> selected = new ArrayList<>();
        var pager = CmdPager.builder("Items", List.of("A", "B", "C"), String::toLowerCase)
                .size(2)
                .action(selected::add)
                .build();

        runPager(pager, "down", "UP", "up", "4", "3");

        assertThat(selected).containsExactly("C");
        assertThat(replies).hasSize(6);
        assertThat(replies.get(0)).contains("3. c", "[Page 2/2, 2 per page]");
        assertThat(replies.get(1)).contains("Already at the bottom");
        assertThat(replies.get(2)).contains("1. a\n2. b", "[Page 1/2, 2 per page]");
        assertThat(replies.get(3)).contains("Already at the top");
        assertThat(replies.get(4)).contains("Invalid index: 4");
        assertThat(replies.get(5)).contains("Query ended");
        assertThat(ctx.isInputting(InputMode.PS)).isFalse();
    }

    @Test
    void continuousSelectionWaitsForEnd() throws Exception {
        List<String> selected = new ArrayList<>();
        var pager = CmdPager.builder("Items", List.of("A", "B"), value -> value)
                .continuous(true)
                .action(selected::add)
                .build();

        runPager(pager, "2", "1", "End");

        assertThat(selected).containsExactly("B", "A");
        assertThat(replies.getLast()).contains("Query ended");
    }

    @Test
    void cancellingTheContextReleasesThePager() throws Exception {
        var pager = CmdPager.builder("Items", List.of("A"), value -> value).build();
        var task = workers.submit(() -> pager.start(ctx));
        awaitInput();
        ctx.cancelInput(InputMode.PS);
        task.get(2, TimeUnit.SECONDS);

        assertThat(replies.getLast()).contains("Timed out");
        assertThat(ctx.isInputting(InputMode.PS)).isFalse();
    }

    @Test
    void replacingACoverablePagerLeavesNoWaitAfterTimeout() throws Exception {
        var pager = CmdPager.builder("Items", List.of("A"), value -> value).coverable(true).build();
        var task = workers.submit(() -> pager.start(ctx));
        awaitInput();

        assertThat(ctx.input(InputMode.PS, "next", 0)).isEmpty();
        task.get(2, TimeUnit.SECONDS);

        assertThat(ctx.isInputting(InputMode.PS)).isFalse();
        assertThat(inputs.response(message("next"))).isFalse();
    }

    private void runPager(CmdPager<String> pager, String... commands) throws Exception {
        var task = workers.submit(() -> pager.start(ctx));
        for (String command : commands) {
            awaitInput();
            assertThat(inputs.response(message(command))).isTrue();
        }
        task.get(2, TimeUnit.SECONDS);
    }

    private void awaitInput() {
        await().pollInterval(Duration.ofMillis(10)).atMost(Duration.ofSeconds(2))
                .until(() -> ctx.isInputting(InputMode.PS));
    }

    private static PrivateMsgEvent message(String text) {
        return new PrivateMsgEvent("bot", "sender", "id", "Sender", MsgContent.of(text), false);
    }
}
