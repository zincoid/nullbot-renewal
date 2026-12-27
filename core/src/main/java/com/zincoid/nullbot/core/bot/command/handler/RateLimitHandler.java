package com.zincoid.nullbot.core.bot.command.handler;

import com.zincoid.nullbot.api.cmd.CmdContext;
import com.zincoid.nullbot.core.module.i18n.Text;
import com.zincoid.nullbot.core.module.rule.GroupRateLimiter;
import com.zincoid.nullbot.spi.event.GroupMsgEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * 限速处理器：在指令执行前按群设置做速率限制。
 * <p>Rate limit handler: limits command execution by group settings.</p>
 */
@Slf4j
@Order(5)
@Component
@RequiredArgsConstructor
public class RateLimitHandler implements CmdHandler {

    private final GroupRateLimiter groupRateLimiter;

    @Override
    public void handle(CmdContext ctx, CmdChain chain) {
        if (ctx.event() instanceof GroupMsgEvent event
                && !groupRateLimiter.tryConsume(event.groupId(), event.userId(), ctx.cmd().name())) {
            log.info("Rate limit exceeded: group={}, user={}, cmd={}",
                    event.groupId(), event.userId(), ctx.cmd().name());
            ctx.send(Text.TOO_MANY_REQUESTS);
            return;
        }
        chain.next();
    }
}
