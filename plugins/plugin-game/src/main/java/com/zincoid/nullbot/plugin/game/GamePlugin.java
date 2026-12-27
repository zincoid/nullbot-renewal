package com.zincoid.nullbot.plugin.game;

import com.zincoid.nullbot.core.bot.cmd.Cmd;
import com.zincoid.nullbot.core.bot.plugin.Plugin;
import com.zincoid.nullbot.core.bot.plugin.PluginContext;
import com.zincoid.nullbot.plugin.game.cmd.GuessCmd;
import com.zincoid.nullbot.plugin.game.cmd.QuizCmd;
import com.zincoid.nullbot.plugin.game.cmd.WifeCmd;
import com.zincoid.nullbot.plugin.game.service.GameResources;
import lombok.extern.slf4j.Slf4j;

import java.nio.file.Path;
import java.util.List;

/**
 * 游戏插件：Wife、Guess 与 Quiz 共用一个插件数据目录。
 * <p>Game plugin: Wife, Guess, and Quiz share one plugin data directory.</p>
 */
@Slf4j
public class GamePlugin implements Plugin {

    private volatile List<Cmd> commands = List.of();

    @Override
    public String id() {
        return "game";
    }

    @Override
    public List<Cmd> cmds() {
        return commands;
    }

    @Override
    public void start(PluginContext context) {
        Path dataDir = context.dataDir();
        GameResources resources = new GameResources(dataDir);
        commands = List.of(
                new WifeCmd(context.users(), resources),
                new GuessCmd(context.config(), resources),
                new QuizCmd(context.model()));
        log.info("Game resources: {}", dataDir);
    }

    @Override
    public void stop() {
        commands = List.of();
    }
}
