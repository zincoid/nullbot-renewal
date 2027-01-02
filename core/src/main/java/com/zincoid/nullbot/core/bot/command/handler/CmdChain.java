package com.zincoid.nullbot.core.bot.command.handler;

import com.zincoid.nullbot.api.cmd.CmdArgs;
import com.zincoid.nullbot.api.cmd.CmdContext;

import java.util.Iterator;
import java.util.List;

/**
 * 每次指令执行独立持有处理器迭代器和参数游标。
 * <p>Each command invocation owns its handler iterator and argument cursor.
 */
public class CmdChain {

    private final Iterator<CmdHandler> handlers;
    private final CmdContext context;
    private CmdArgs args;

    public CmdChain(List<CmdHandler> handlers, CmdContext context) {
        this.handlers = handlers.iterator();
        this.context = context;
    }

    /**
     * 继续执行下一个处理器，处理器用尽后直接返回。
     * <p>Runs the next handler if one remains.
     */
    public void next() {
        if (handlers.hasNext()) {
            handlers.next().handle(context, this);
        }
    }

    CmdArgs args() {
        // Permission and help checks skip parsing, and only the command advances the cursor
        if (args == null) {
            args = CmdArgs.of(context.params(), context.language());
        }
        return args;
    }
}
