package com.zincoid.nullbot.plugin.say;

import com.zincoid.nullbot.core.bot.cmd.Cmd;
import com.zincoid.nullbot.core.bot.plugin.Plugin;
import com.zincoid.nullbot.core.bot.plugin.PluginContext;
import com.zincoid.nullbot.plugin.say.cmd.SayCmd;
import com.zincoid.nullbot.plugin.say.service.AvatarService;

import java.util.List;

/**
 * 语录插件：注册 Say 指令，渲染随机语录卡片。
 * <p>Say plugin: registers the Say command that renders random quote cards.</p>
 */
public class SayPlugin implements Plugin {

    private volatile List<Cmd> commands = List.of();

    @Override
    public String id() {
        return "say";
    }

    @Override
    public List<Cmd> cmds() {
        return commands;
    }

    @Override
    public void start(PluginContext context) {
        AvatarService avatars = new AvatarService(context.http());
        commands = List.of(new SayCmd(context.quotes(), context.renderer(), avatars));
    }

    @Override
    public void stop() {
        commands = List.of();
    }
}
