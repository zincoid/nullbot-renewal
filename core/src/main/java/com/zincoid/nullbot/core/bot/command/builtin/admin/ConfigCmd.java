package com.zincoid.nullbot.core.bot.command.builtin.admin;

import com.zincoid.nullbot.api.cmd.Cmd;
import com.zincoid.nullbot.api.cmd.CmdArgs;
import com.zincoid.nullbot.api.cmd.CmdContext;
import com.zincoid.nullbot.api.cmd.CmdException;
import com.zincoid.nullbot.api.cmd.CmdMapping;
import com.zincoid.nullbot.api.exception.BotException;
import com.zincoid.nullbot.api.model.Access;
import com.zincoid.nullbot.api.model.Language;
import com.zincoid.nullbot.core.module.config.ConfigKey;
import com.zincoid.nullbot.core.module.config.ConfigService;
import com.zincoid.nullbot.core.module.i18n.Text;
import com.zincoid.nullbot.spi.event.GroupMsgEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.stream.Collectors;

/**
 * 配置指令：查看或修改机器人配置。
 * <p>Config command: views or updates bot configuration.</p>
 */
@CmdMapping({"Config", "配置"})
@Component
@RequiredArgsConstructor
public class ConfigCmd implements Cmd {

    private final ConfigService configService;

    // ════ Run ═════════════════════

    @Override
    public void run(CmdContext ctx, GroupMsgEvent event, CmdArgs args) {
        if (args.isEmpty()) {
            ctx.send(list(ctx));
            return;
        }
        ConfigKey conf = conf(ctx, args.next());
        if (!args.hasNext()) {
            ctx.send(conf.getKey() + " = " + display(ctx, conf, configService.getString(conf)));
            return;
        }
        String value = args.rest();
        if ("reset".equalsIgnoreCase(value)) {
            reset(conf);
            ctx.send(Text.CONFIG_RESET, conf.getKey());
            return;
        }
        save(conf, value);
        ctx.send(Text.CONFIG_UPDATED, conf.getKey(), display(ctx, conf, configService.getString(conf)));
    }

    // ════ Helpers ═════════════════

    private String list(CmdContext ctx) {
        StringBuilder text = new StringBuilder(ctx.text(Text.CONFIG_HEADER));
        for (ConfigKey conf : ConfigKey.values())
            text.append("\n").append(conf.getKey()).append(" = ")
                    .append(display(ctx, conf, configService.getString(conf)));
        return text.toString();
    }

    private void save(ConfigKey conf, String value) {
        try {
            configService.update(conf, value);
        } catch (BotException e) {
            if (e.kind() == BotException.Kind.INVALID || e.kind() == BotException.Kind.NOT_FOUND) {
                throw CmdException.warn(e.getMessage());
            }
            throw e;
        }
    }

    private void reset(ConfigKey conf) {
        save(conf, conf.getDefaultValue());
    }

    private static ConfigKey conf(CmdContext ctx, String raw) {
        for (ConfigKey conf : ConfigKey.values())
            if (conf.getKey().equalsIgnoreCase(raw) || conf.name().equalsIgnoreCase(raw))
                return conf;
        throw ctx.warn(Text.CONFIG_UNKNOWN_KEY, raw);
    }

    private static String display(CmdContext ctx, ConfigKey conf, String value) {
        if (conf == ConfigKey.AI_PROVIDER_API_KEY && value != null && !value.isBlank()) return "****";
        return value == null || value.isEmpty() ? ctx.text(Text.CONFIG_EMPTY) : value;
    }

    // ════ Cmd ═════════════════════

    @Override
    public Access getAccess() {
        return Access.ADMIN;
    }

    @Override
    public String getHelp(Language language) {
        String keys = Arrays.stream(ConfigKey.values())
                .map(ConfigKey::getKey)
                .collect(Collectors.joining(", "));
        return language == Language.EN ? """
                Config
                Views or updates bot configuration.
                Usage: Config
                       Config <key>
                       Config <key> <value>
                       Config <key> reset
                Keys: %s
                Aliases: 配置
                Access: >=2(admin)""".formatted(keys) : """
                Config
                查看或修改机器人配置。
                用法：Config
                      Config <key>
                      Config <key> <value>
                      Config <key> reset
                配置项：%s
                别名：配置
                权限：>=2(admin)""".formatted(keys);
    }
}
