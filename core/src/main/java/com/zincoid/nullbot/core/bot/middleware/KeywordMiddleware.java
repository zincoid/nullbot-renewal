package com.zincoid.nullbot.core.bot.middleware;

import com.zincoid.nullbot.api.cmd.CmdArgs;
import com.zincoid.nullbot.core.bot.command.CmdDispatcher;
import com.zincoid.nullbot.core.bot.command.CmdRequest;
import com.zincoid.nullbot.core.module.rule.GroupKeywordService;
import com.zincoid.nullbot.core.platform.persistence.po.GroupKeyword;
import com.zincoid.nullbot.spi.event.BotEvent;
import com.zincoid.nullbot.spi.event.GroupMsgEvent;
import com.zincoid.nullbot.spi.port.BotClient;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

/**
 * 按规则编号依次派发匹配的群关键词指令，保留原消息供后续处理。
 * <p>Dispatches matching group commands in rule id order without consuming the message.
 */
@Slf4j
@Order(2)
@Component
@RequiredArgsConstructor
public class KeywordMiddleware implements Middleware {

    private final GroupKeywordService groupKeywordService;
    private final CmdDispatcher cmdDispatcher;

    /**
     * 按群关键词规则派发合成指令，事件继续传递。
     * <p>Dispatches commands synthesized from group keyword rules and passes the event on.
     *
     * @param client the outbound port
     * @param event  the inbound event
     * @param chain  the remaining middleware chain
     */
    @Override
    public void handle(BotClient client, BotEvent event, MiddlewareChain chain) {
        if (event instanceof GroupMsgEvent e) {
            react(client, e);
        }
        chain.doHandle(client, event);
    }

    private void react(BotClient client, GroupMsgEvent event) {
        String text = event.content().text();
        if (text.isBlank()) return;
        for (GroupKeyword rule : groupKeywordService.listEnabled(event.groupId())) {
            if (rule.getKeyword().isBlank() || !text.contains(rule.getKeyword())) continue;
            List<String> resolved = CmdArgs.of(rule.getArgs()).resolve(Map.of(
                    "userId", event.userId(),
                    "groupId", event.groupId()
            )).getRaw();
            log.info("Keyword matched: group={}, keyword={}, cmd={}",
                    event.groupId(), rule.getKeyword(), rule.getCmd());
            // Admin rules skip level checks but still respect the group command setting
            cmdDispatcher.dispatch(client, event, new CmdRequest(rule.getCmd(), resolved), false);
        }
    }
}
