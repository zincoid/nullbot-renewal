package com.zincoid.nullbot.adapter.stdin;

import com.zincoid.nullbot.spi.event.BotEvent;
import com.zincoid.nullbot.spi.event.GroupJoinEvent;
import com.zincoid.nullbot.spi.event.GroupLeaveEvent;
import com.zincoid.nullbot.spi.event.GroupMsgEvent;
import com.zincoid.nullbot.spi.event.GroupPokeEvent;
import com.zincoid.nullbot.spi.event.GroupRecallEvent;
import com.zincoid.nullbot.spi.event.PrivateMsgEvent;
import com.zincoid.nullbot.spi.event.PrivatePokeEvent;
import com.zincoid.nullbot.spi.event.PrivateRecallEvent;
import com.zincoid.nullbot.spi.model.MsgContent;
import com.zincoid.nullbot.spi.port.BotServer;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;

/**
 * Stdin 入站适配器：将终端输入转换为 SPI 事件并交给 {@link BotServer}。
 * <p>Stdin inbound adapter: maps terminal input to SPI events for {@link BotServer}.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class StdinListener {

    private final BotServer server;
    private final StdinClient client;

    // ════ Input ═══════════════════

    @PostConstruct
    void start() {
        Thread.ofVirtual().name("stdin-input").start(this::loop);
        log.info("Stdin adapter ready: selfId={} userId={} groupId={}",
                StdinClient.SELF_ID, StdinClient.USER_ID, StdinClient.GROUP_ID);
        log.info("""
                Cmd List:
                1. msg g|p <text>
                2. poke g|p
                3. recall g|p|ga <sequence>
                4. join
                5. leave [kick]""");
    }

    private void loop() {
        try (BufferedReader in = new BufferedReader(new InputStreamReader(System.in))) {
            String line;
            while ((line = in.readLine()) != null) {
                if (line.isBlank()) continue;
                BotEvent event = parse(line.strip());
                if (event != null) {
                    server.handle(client, event);
                }
            }
        } catch (IOException e) {
            log.warn("Input closed: {}", e.getMessage());
        }
    }

    private BotEvent parse(String line) {
        String[] parts = line.split("\\s+", 3);
        String cmd = parts[0];
        String firstArgument = parts.length > 1 ? parts[1] : "";
        String secondArgument = parts.length > 2 ? parts[2] : "";
        return switch (cmd) {
            case "msg" -> msg(firstArgument, secondArgument);
            case "poke" -> poke(firstArgument);
            case "recall" -> recall(firstArgument, secondArgument);
            case "join" -> join();
            case "leave" -> leave(firstArgument);
            default -> {
                log.warn("Unknown operation: {}", cmd);
                yield null;
            }
        };
    }

    // ════ Events ══════════════════

    private BotEvent msg(String scope, String text) {
        if (text.isEmpty()) return null;
        MsgContent content = StdinMapper.fromStdin(text);
        return switch (scope) {
            case "g" -> new GroupMsgEvent(
                    StdinClient.SELF_ID,
                    StdinClient.GROUP_ID,
                    StdinClient.USER_ID,
                    client.record(StdinClient.USER_ID, content),
                    StdinClient.USER_NICKNAME,
                    content,
                    false
            );
            case "p" -> new PrivateMsgEvent(
                    StdinClient.SELF_ID,
                    StdinClient.USER_ID,
                    client.record(StdinClient.USER_ID, content),
                    StdinClient.USER_NICKNAME,
                    content,
                    false
            );
            default -> {
                log.warn("Unknown scope: {}", scope);
                yield null;
            }
        };
    }

    private BotEvent poke(String scope) {
        return switch (scope) {
            case "g" -> new GroupPokeEvent(
                    StdinClient.SELF_ID,
                    StdinClient.GROUP_ID,
                    StdinClient.USER_ID,
                    StdinClient.SELF_ID
            );
            case "p" -> new PrivatePokeEvent(
                    StdinClient.SELF_ID,
                    StdinClient.USER_ID,
                    StdinClient.SELF_ID
            );
            default -> {
                log.warn("Unknown scope: {}", scope);
                yield null;
            }
        };
    }

    private BotEvent recall(String scope, String sequence) {
        if (sequence.isBlank()) return null;
        String id = client.messageId(sequence);
        return switch (scope) {
            case "g", "ga" -> new GroupRecallEvent(
                    StdinClient.SELF_ID,
                    StdinClient.GROUP_ID,
                    StdinClient.USER_ID,
                    id,
                    "ga".equals(scope)
                            ? StdinClient.ADMIN_ID
                            : StdinClient.USER_ID
            );
            case "p" -> new PrivateRecallEvent(
                    StdinClient.SELF_ID,
                    StdinClient.USER_ID,
                    id
            );
            default -> {
                log.warn("Unknown scope: {}", scope);
                yield null;
            }
        };
    }

    private GroupJoinEvent join() {
        return new GroupJoinEvent(
                StdinClient.SELF_ID,
                StdinClient.GROUP_ID,
                StdinClient.USER_ID,
                StdinClient.ADMIN_ID
        );
    }

    private GroupLeaveEvent leave(String mode) {
        boolean kicked = "kick".equals(mode);
        return new GroupLeaveEvent(
                StdinClient.SELF_ID,
                StdinClient.GROUP_ID,
                StdinClient.USER_ID,
                kicked ? StdinClient.ADMIN_ID : StdinClient.USER_ID,
                kicked
        );
    }
}
