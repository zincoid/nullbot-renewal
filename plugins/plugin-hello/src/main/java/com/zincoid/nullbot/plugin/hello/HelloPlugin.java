package com.zincoid.nullbot.plugin.hello;

import com.zincoid.nullbot.core.bot.cmd.Cmd;
import com.zincoid.nullbot.core.bot.plugin.Plugin;
import com.zincoid.nullbot.core.bot.plugin.PluginContext;
import com.zincoid.nullbot.core.module.ai.tool.Tool;
import com.zincoid.nullbot.plugin.hello.cmd.HelloCmd;
import com.zincoid.nullbot.plugin.hello.tool.HelloTool;

import java.util.List;

/**
 * 示例插件：注册 Hello 指令与测试工具。
 * <p>Sample plugin registering the Hello command and a test tool.</p>
 */
public class HelloPlugin implements Plugin {

    private volatile List<Cmd> commands = List.of();

    @Override
    public String id() {
        return "hello";
    }

    @Override
    public List<Cmd> cmds() {
        return commands;
    }

    @Override
    public List<Tool> tools() {
        return List.of(new HelloTool());
    }

    @Override
    public void start(PluginContext context) {
        String subtitle = id() + " " + version();
        commands = List.of(new HelloCmd(context.properties(), context.renderer(), subtitle));
    }

    @Override
    public void stop() {
        commands = List.of();
    }
}
