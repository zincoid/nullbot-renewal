package com.zincoid.nullbot.core.bot.command.handler;

import com.zincoid.nullbot.api.cmd.CmdContext;
import com.zincoid.nullbot.core.module.i18n.Text;
import com.zincoid.nullbot.spi.event.GroupMsgEvent;
import com.zincoid.nullbot.spi.event.PrivateMsgEvent;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 收到 {@code --help} / {@code -H} 时输出指令帮助。
 * <p>Outputs command help on {@code --help} / {@code -H}.</p>
 */
@Order(2)
@Component
public class HelpHandler implements CmdHandler {

    @Override
    public void handle(CmdContext ctx, CmdChain chain) {
        List<String> params = ctx.params();
        String first = params.isEmpty() ? "" : params.getFirst();
        if (!"--help".equals(first) && !"-H".equals(first)) {
            chain.next();
            return;
        }
        switch (ctx.event()) {
            case GroupMsgEvent _ -> ctx.send(ctx.cmd().getHelp(ctx.language()));
            case PrivateMsgEvent _ -> ctx.send(Text.HELP_PRIVATE_UNAVAILABLE);
        }
    }
}
