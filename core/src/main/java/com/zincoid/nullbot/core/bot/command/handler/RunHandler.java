package com.zincoid.nullbot.core.bot.command.handler;

import com.zincoid.nullbot.api.cmd.CmdContext;
import com.zincoid.nullbot.spi.event.GroupMsgEvent;
import com.zincoid.nullbot.spi.event.PrivateMsgEvent;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * 末端处理器：执行命令。
 * <p>Terminal handler: executes the command.</p>
 */
@Order(Ordered.LOWEST_PRECEDENCE)
@Component
public class RunHandler implements CmdHandler {

    @Override
    public void handle(CmdContext ctx, CmdChain chain) {
        switch (ctx.event()) {
            case GroupMsgEvent event -> ctx.cmd().run(ctx, event, chain.args());
            case PrivateMsgEvent event -> ctx.cmd().run(ctx, event, chain.args());
        }
    }
}
