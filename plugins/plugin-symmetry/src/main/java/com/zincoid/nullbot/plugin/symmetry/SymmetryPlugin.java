package com.zincoid.nullbot.plugin.symmetry;

import com.zincoid.nullbot.core.bot.cmd.Cmd;
import com.zincoid.nullbot.core.bot.plugin.Plugin;
import com.zincoid.nullbot.core.bot.plugin.PluginContext;
import com.zincoid.nullbot.plugin.symmetry.cmd.SymmetryCmd;
import com.zincoid.nullbot.plugin.symmetry.service.SymmetryService;

import java.util.List;

/**
 * 对称插件：注册图片对称指令。
 * <p>Symmetry plugin registering the image symmetry command.</p>
 */
public class SymmetryPlugin implements Plugin {

    private volatile List<Cmd> commands = List.of();

    @Override
    public String id() {
        return "symmetry";
    }

    @Override
    public List<Cmd> cmds() {
        return commands;
    }

    @Override
    public void start(PluginContext context) {
        SymmetryService service = new SymmetryService(context.http());
        commands = List.of(new SymmetryCmd(service));
    }

    @Override
    public void stop() {
        commands = List.of();
    }
}
