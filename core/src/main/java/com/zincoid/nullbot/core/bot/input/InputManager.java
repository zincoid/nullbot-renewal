package com.zincoid.nullbot.core.bot.input;

import com.zincoid.nullbot.core.platform.exception.BotException;
import com.zincoid.nullbot.spi.event.GroupMsgEvent;
import com.zincoid.nullbot.spi.event.MsgEvent;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Pattern;

/**
 * 输入等待管理器：登记等待中的输入，匹配消息后交付或超时返回。
 * <p>Input wait manager: registers pending inputs, delivers matching messages, or returns on timeout.</p>
 */
@Slf4j
@Component
public class InputManager {

    private final Map<WaitKey, InputEntry> entries = new ConcurrentHashMap<>();

    // ════ Request ═════════════════

    /**
     * 按指定模式等待原会话中的回复。
     * <p>Waits for replies in the original chat using the specified mode.</p>
     *
     * @param mode    the wait mode
     * @param event   the initiating message
     * @param pattern the regular expression the message must match
     * @param timeout the timeout in seconds
     * @return the matched inputs, empty when none arrived
     */
    public List<InputResult> request(InputMode mode, MsgEvent event, String pattern, long timeout) {
        return request(mode, event, pattern, timeout, false);
    }

    /**
     * 按指定模式等待原会话中的回复，可允许后续等待覆盖本次等待。
     * <p>Waits for replies in the original chat and optionally allows a later wait to replace this one.</p>
     *
     * @param mode      the wait mode
     * @param event     the initiating message
     * @param pattern   the regular expression the message must match
     * @param timeout   the timeout in seconds
     * @param coverable whether a later wait may replace this one
     * @return the matched inputs, empty when none arrived
     */
    public List<InputResult> request(InputMode mode, MsgEvent event, String pattern, long timeout, boolean coverable) {
        WaitKey key = WaitKey.of(mode, event);
        if (pattern == null) throw BotException.invalid("Missing key: pattern");
        InputEntry entry = new InputEntry(Pattern.compile(pattern), coverable);
        register(key, entry);
        log.info("Waiting for input: {}, timeout={}s", key, timeout);
        try {
            return entry.future().get(timeout, TimeUnit.SECONDS);
        } catch (TimeoutException e) {
            log.info("Input timeout: {}", key);
            finish(key, entry);
            return entry.future().join();
        } catch (InterruptedException e) {
            finish(key, entry);
            Thread.currentThread().interrupt();
            throw BotException.internal("Input wait interrupted", e);
        } catch (ExecutionException e) {
            throw BotException.internal("Input wait failed", e);
        }
    }

    // ════ Response ════════════════

    /**
     * 把消息交付给当前会话中匹配的个人等待和群组等待。
     * <p>Delivers a message to matching personal and group waits in the current chat.</p>
     *
     * @param event the incoming message
     * @return true when at least one wait accepted the message
     */
    public boolean response(MsgEvent event) {
        String message = event.content().text();
        if (message.isBlank()) return false;
        boolean responded = deliver(InputMode.PS, event, message);
        if (!(event instanceof GroupMsgEvent)) return responded;
        if (deliver(InputMode.GS, event, message)) responded = true;
        if (deliver(InputMode.GM, event, message)) responded = true;
        return responded;
    }

    // ════ Management ══════════════

    /**
     * 检查原会话中指定模式的等待是否仍在进行。
     * <p>Checks for a pending wait in the specified mode and chat.</p>
     *
     * @param mode  the wait mode
     * @param event the message identifying the chat and sender
     * @return true when a wait is pending
     */
    public boolean isWaiting(InputMode mode, MsgEvent event) {
        return entries.containsKey(WaitKey.of(mode, event));
    }

    /**
     * 取消原会话中指定模式的等待，使其返回已收到的输入。
     * <p>Cancels the matching wait and returns collected inputs to the waiting caller.</p>
     *
     * @param mode  the wait mode
     * @param event the message identifying the chat and sender
     */
    public void cancelWait(InputMode mode, MsgEvent event) {
        finish(WaitKey.of(mode, event), null);
    }

    // ════ Helpers ═════════════════

    private void register(WaitKey key, InputEntry entry) {
        entries.compute(key, (_, previous) -> {
            if (previous == null) return entry;
            if (!previous.coverable()) throw BotException.conflict("Input conflict: " + key);
            previous.finish();
            return entry;
        });
    }

    private void finish(WaitKey key, InputEntry expected) {
        entries.computeIfPresent(key, (_, current) -> {
            if (expected != null && current != expected) return current;
            current.finish();
            return null;
        });
    }

    private boolean deliver(InputMode mode, MsgEvent event, String message) {
        WaitKey key = WaitKey.of(mode, event);
        InputEntry entry = entries.get(key);
        if (entry == null || !entry.pattern().matcher(message).matches()) return false;

        // Match outside the map lock. A replacement must never receive the old match.
        AtomicBoolean accepted = new AtomicBoolean();
        entries.computeIfPresent(key, (_, current) -> {
            if (current != entry) return current;
            accepted.set(true);
            current.values().add(new InputResult(event.userId(), message));
            if (mode == InputMode.GM) return current;
            current.finish();
            return null;
        });
        if (accepted.get()) log.info("Input received: {}, user={}", key, event.userId());
        return accepted.get();
    }

    // ════ Records ═════════════════

    private record InputEntry(Pattern pattern, boolean coverable, List<InputResult> values,
                              CompletableFuture<List<InputResult>> future) {

        InputEntry(Pattern pattern, boolean coverable) {
            this(pattern, coverable, new ArrayList<>(), new CompletableFuture<>());
        }

        void finish() {
            future.complete(List.copyOf(values));
        }
    }

    private record WaitKey(InputMode mode, String groupId, String userId) {

        static WaitKey of(InputMode mode, MsgEvent event) {
            if (mode == null) throw BotException.invalid("Missing key: mode");
            if (event == null) throw BotException.invalid("Missing key: event");

            String groupId = null;
            if (event instanceof GroupMsgEvent group) {
                groupId = group.groupId();
                if (groupId == null || groupId.isBlank()) throw BotException.invalid("Missing key: groupId");
            }

            return switch (mode) {
                case PS -> {
                    String userId = event.userId();
                    if (userId == null || userId.isBlank()) throw BotException.invalid("Missing key: userId");
                    yield new WaitKey(mode, groupId, userId);
                }
                case GS, GM -> {
                    if (groupId == null) throw BotException.invalid("Group input requires a group event");
                    yield new WaitKey(mode, groupId, null);
                }
            };
        }
    }
}
