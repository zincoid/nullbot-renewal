package com.zincoid.nullbot.core.bot;

import com.zincoid.nullbot.core.bot.account.BotSessionHolder;
import com.zincoid.nullbot.core.bot.command.CmdDispatcher;
import com.zincoid.nullbot.core.bot.middleware.Middleware;
import com.zincoid.nullbot.core.bot.middleware.MiddlewareChain;
import com.zincoid.nullbot.core.module.identity.GroupService;
import com.zincoid.nullbot.core.module.identity.UserService;
import com.zincoid.nullbot.spi.event.BotEvent;
import com.zincoid.nullbot.spi.event.GroupEvent;
import com.zincoid.nullbot.spi.event.MsgEvent;
import com.zincoid.nullbot.spi.port.BotClient;
import com.zincoid.nullbot.spi.port.BotServer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 过滤入站事件，依次运行中间件，并将未消费的消息交给指令分发器。
 * <p>Filters inbound events and forwards messages left unhandled by middleware to command dispatch.</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class BotDispatcher implements BotServer {

    private final BotSessionHolder sessionHolder;
    private final GroupService groupService;
    private final UserService userService;
    private final List<Middleware> middlewares;
    private final CmdDispatcher cmdDispatcher;

    /**
     * 异步处理入站事件。
     * <p>Handles an inbound event asynchronously.</p>
     *
     * @param client the outbound port
     * @param event  the inbound event
     */
    @Async("AsyncRunner")
    @Override
    public void handle(BotClient client, BotEvent event) {
        try {
            BotSessionHolder.Session session = sessionHolder.current();
            if (session == null || !session.selfId().equals(event.selfId())) {
                log.debug("Event ignored: self={}", event.selfId());
                return;
            }
            if (event instanceof GroupEvent e
                    && groupService.isBanned(e.groupId())) {
                log.debug("Event banned: group={}", e.groupId());
                return;
            }
            if (userService.isBanned(event.userId())) {
                log.debug("Event banned: user={}", event.userId());
                return;
            }
            log.debug("Event dispatched: {}", event);
            if (new MiddlewareChain(middlewares).process(client, event)) return;
            if (event instanceof MsgEvent e) {
                cmdDispatcher.dispatch(client, e);
            }
        } catch (Exception e) {
            log.error("Event failed: {}", e.getMessage(), e);
        }
    }
}
