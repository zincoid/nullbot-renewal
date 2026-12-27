package com.zincoid.nullbot.plugin.sb6657;

import com.zincoid.nullbot.core.bot.cmd.Cmd;
import com.zincoid.nullbot.core.bot.plugin.Plugin;
import com.zincoid.nullbot.core.bot.plugin.PluginContext;
import com.zincoid.nullbot.plugin.sb6657.cmd.SB6657Cmd;
import com.zincoid.nullbot.plugin.sb6657.service.SB6657Service;

import java.util.List;

/**
 * SB6657 插件：注册随机玩机器烂梗指令。
 * <p>SB6657 plugin registering the random 玩机器 meme command.</p>
 */
public class SB6657Plugin implements Plugin {

    private volatile List<Cmd> commands = List.of();

    @Override
    public String id() {
        return "sb6657";
    }

    @Override
    public List<Cmd> cmds() {
        return commands;
    }

    @Override
    public void start(PluginContext context) {
        SB6657Service service = new SB6657Service(context.http());
        commands = List.of(new SB6657Cmd(service));
    }

    @Override
    public void stop() {
        commands = List.of();
    }
}
