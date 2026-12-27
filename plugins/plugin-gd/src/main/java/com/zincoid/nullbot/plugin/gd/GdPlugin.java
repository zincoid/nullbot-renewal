package com.zincoid.nullbot.plugin.gd;

import com.zincoid.nullbot.core.bot.cmd.Cmd;
import com.zincoid.nullbot.core.bot.plugin.Plugin;
import com.zincoid.nullbot.core.bot.plugin.PluginContext;
import com.zincoid.nullbot.plugin.gd.cmd.GdCmd;
import com.zincoid.nullbot.plugin.gd.cmd.GddlCmd;
import com.zincoid.nullbot.plugin.gd.config.GdConfig;
import com.zincoid.nullbot.plugin.gd.render.GdImagePresenter;
import com.zincoid.nullbot.plugin.gd.render.GdPresenter;
import com.zincoid.nullbot.plugin.gd.render.GdTextPresenter;
import com.zincoid.nullbot.plugin.gd.service.GdHttp;
import com.zincoid.nullbot.plugin.gd.service.GdLevelService;
import com.zincoid.nullbot.plugin.gd.service.GdProgressService;
import com.zincoid.nullbot.plugin.gd.service.GdSongService;
import com.zincoid.nullbot.plugin.gd.service.GddlService;
import com.zincoid.nullbot.plugin.gd.store.GdBindings;
import com.zincoid.nullbot.plugin.gd.store.GdProgressStore;
import lombok.extern.slf4j.Slf4j;

import java.util.List;

/**
 * GD 插件：注册几何冲刺查询、歌曲文件、本地进度与 GDDL 指令。
 * <p>GD plugin registering Geometry Dash queries, song files, local progress, and GDDL commands.</p>
 */
@Slf4j
public class GdPlugin implements Plugin {

    private volatile List<Cmd> commands = List.of();
    private volatile GdProgressService progress;

    @Override
    public String id() {
        return "gd";
    }

    @Override
    public List<Cmd> cmds() {
        return commands;
    }

    @Override
    public void start(PluginContext context) {
        GdConfig loaded = GdConfig.load(context.properties());
        GdHttp http = new GdHttp(context.http(), loaded);
        GdLevelService levels = new GdLevelService(loaded, http);
        GddlService gddl = new GddlService(loaded, http);
        GdProgressStore store = GdProgressStore.open(context.dataDir());
        try {
            GdBindings bindings = GdBindings.load(context.dataDir());
            GdPresenter text = new GdTextPresenter();
            GdPresenter presenter;
            try {
                presenter = new GdImagePresenter(context.renderer(), text);
            } catch (RuntimeException e) {
                log.warn("GD image renderer unavailable; using text output", e);
                presenter = text;
            }
            GdProgressService progress = new GdProgressService(store, levels, gddl, loaded, http);
            GdSongService songs = new GdSongService(http);

            this.progress = progress;
            commands = List.of(
                    new GdCmd(levels, gddl, presenter, progress, songs),
                    new GddlCmd(gddl, presenter, bindings));
            log.info("GD config: gddl={}, thumbnail={}, cacheTtl={}s, tierCacheTtl={}s, "
                            + "unratedCacheTtl={}s, tierExponent={}, connectTimeout={}s, "
                            + "requestTimeout={}s, retries={}, proxy={}",
                    loaded.gddlBase(), loaded.thumbnailBase(),
                    loaded.cacheTtl().toSeconds(), loaded.tierCacheTtl().toSeconds(),
                    loaded.unratedCacheTtl().toSeconds(), loaded.tierExponent(),
                    loaded.connectTimeout().toSeconds(), loaded.requestTimeout().toSeconds(),
                    loaded.retries(), loaded.proxy().isBlank() ? "none" : "set");
        } catch (RuntimeException | Error e) {
            store.close();
            throw e;
        }
    }

    @Override
    public void stop() {
        commands = List.of();
        GdProgressService current = progress;
        progress = null;
        if (current != null) current.close();
    }
}
