package com.zincoid.nullbot.core.bot.input;

import com.zincoid.nullbot.api.exception.BotException;
import com.zincoid.nullbot.api.input.InputMode;
import com.zincoid.nullbot.api.input.InputResult;
import com.zincoid.nullbot.spi.event.GroupMsgEvent;
import com.zincoid.nullbot.spi.event.PrivateMsgEvent;
import com.zincoid.nullbot.spi.model.MsgContent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;

class InputManagerTests {

    private final InputManager inputs = new InputManager();
    private final ExecutorService workers = Executors.newVirtualThreadPerTaskExecutor();
    private final GroupMsgEvent start = group("one", "a", "start");

    @AfterEach
    void close() {
        workers.shutdownNow();
        workers.close();
    }

    @Test
    void personalWaitIsScopedToChatSenderAndPattern() throws Exception {
        var result = request(InputMode.PS, false);

        assertThat(inputs.response(group("two", "a", "1"))).isFalse();
        assertThat(inputs.response(group("one", "b", "1"))).isFalse();
        assertThat(inputs.response(group("one", "a", "no"))).isFalse();
        assertThat(inputs.response(new PrivateMsgEvent("bot", "a", "id", "a",
                MsgContent.of("1"), false))).isFalse();
        assertThat(inputs.response(group("one", "a", "1"))).isTrue();

        assertThat(result.get(2, TimeUnit.SECONDS)).containsExactly(new InputResult("a", "1"));
        assertThat(inputs.isWaiting(InputMode.PS, start)).isFalse();
    }

    @Test
    void oneMessageCanSatisfyAllThreeScopesAndCancellationReturnsCollectedReplies() throws Exception {
        var personal = request(InputMode.PS, false);
        var first = request(InputMode.GS, false);
        var all = request(InputMode.GM, false);

        assertThat(inputs.response(group("one", "a", "1"))).isTrue();
        assertThat(inputs.response(group("one", "b", "2"))).isTrue();
        inputs.cancelWait(InputMode.GM, start);

        var reply = new InputResult("a", "1");
        assertThat(personal.get(2, TimeUnit.SECONDS)).containsExactly(reply);
        assertThat(first.get(2, TimeUnit.SECONDS)).containsExactly(reply);
        assertThat(all.get(2, TimeUnit.SECONDS)).containsExactly(reply, new InputResult("b", "2"));
        assertThat(inputs.response(group("one", "b", "3"))).isFalse();
    }

    @Test
    void replacementCompletesOnlyThePreviousWait() throws Exception {
        var previous = request(InputMode.GM, true);
        inputs.response(group("one", "a", "1"));
        var next = workers.submit(() -> inputs.request(InputMode.GM, start, "[0-9]", 5, false));

        assertThat(previous.get(2, TimeUnit.SECONDS)).containsExactly(new InputResult("a", "1"));
        assertThatThrownBy(() -> inputs.request(InputMode.GM, start, ".", 0, false))
                .isInstanceOf(BotException.class).hasMessageContaining("conflict");
        inputs.response(group("one", "a", "2"));
        inputs.cancelWait(InputMode.GM, start);

        assertThat(next.get(2, TimeUnit.SECONDS)).containsExactly(new InputResult("a", "2"));
    }

    @Test
    void onlyOneConcurrentReplyCanConsumeASingleWait() throws Exception {
        var result = request(InputMode.GS, false);
        CountDownLatch go = new CountDownLatch(1);
        List<Future<Boolean>> replies = IntStream.range(0, 32)
                .mapToObj(i -> workers.submit(() -> {
                    go.await();
                    return inputs.response(group("one", "user" + i, "1"));
                })).toList();
        go.countDown();

        int accepted = 0;
        for (Future<Boolean> reply : replies) {
            if (reply.get(2, TimeUnit.SECONDS)) {
                accepted++;
            }
        }
        assertThat(accepted).isOne();
        assertThat(result.get(2, TimeUnit.SECONDS)).hasSize(1);
    }

    @Test
    void interruptedWaitIsRemovedAndPreservesTheInterruptFlag() throws Exception {
        var result = workers.submit(() -> {
            Thread.currentThread().interrupt();
            assertThatThrownBy(() -> inputs.request(InputMode.PS, start, ".", 5, false))
                    .isInstanceOf(BotException.class)
                    .hasCauseInstanceOf(InterruptedException.class);
            return Thread.currentThread().isInterrupted();
        });

        assertThat(result.get(2, TimeUnit.SECONDS)).isTrue();
        assertThat(inputs.isWaiting(InputMode.PS, start)).isFalse();
    }

    @Test
    void timeoutRemovesTheWait() {
        assertThat(inputs.request(InputMode.PS, start, ".", 0, false)).isEmpty();
        assertThat(inputs.isWaiting(InputMode.PS, start)).isFalse();
        assertThat(inputs.response(group("one", "a", "1"))).isFalse();
    }

    private Future<List<InputResult>> request(InputMode mode, boolean replaceable) {
        var result = workers.submit(() -> inputs.request(mode, start, "[0-9]", 5, replaceable));
        await().pollInterval(Duration.ofMillis(10)).atMost(Duration.ofSeconds(2))
                .until(() -> inputs.isWaiting(mode, start));
        return result;
    }

    private static GroupMsgEvent group(String group, String user, String text) {
        return new GroupMsgEvent("bot", group, user, "id", user, MsgContent.of(text), false);
    }
}
