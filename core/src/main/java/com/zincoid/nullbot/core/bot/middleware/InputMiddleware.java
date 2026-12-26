package com.zincoid.nullbot.core.bot.middleware;

import com.zincoid.nullbot.core.bot.input.InputManager;
import com.zincoid.nullbot.spi.event.BotEvent;
import com.zincoid.nullbot.spi.event.MsgEvent;
import com.zincoid.nullbot.spi.port.BotClient;
import lombok.RequiredArgsConstructor;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * 输入中间件：把群聊/私聊消息交付给等待中的输入，命中时消费事件。
 * <p>Input middleware: delivers group and private messages to pending inputs and consumes the event on a match.</p>
 */
@Order(1)
@Component
@RequiredArgsConstructor
public class InputMiddleware implements Middleware {

    private final InputManager inputManager;

    // ════ Handle ══════════════════

    /**
     * 把消息交付给等待中的输入，命中时消费事件。
     * <p>Delivers messages to pending inputs and consumes the event on a match.</p>
     *
     * @param client the outbound port
     * @param event  the inbound event
     * @param chain  the remaining middleware chain
     */
    @Override
    public void handle(BotClient client, BotEvent event, MiddlewareChain chain) {
        if (event instanceof MsgEvent e && inputManager.response(e)) {
            chain.consume();
            return;
        }
        chain.doHandle(client, event);
    }
}
