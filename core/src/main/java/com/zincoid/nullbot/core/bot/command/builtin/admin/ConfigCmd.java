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
import com.zincoid.nullbot.core.platform.persistence.po.Config;
import com.zincoid.nullbot.spi.event.GroupMsgEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 配置指令：查看或修改机器人配置。
 * <p>Config command: views or updates bot configuration.
 */
@CmdMapping({"Config", "配置"})
@Component
@RequiredArgsConstructor
public class ConfigCmd implements Cmd {

    private final ConfigService configService;

    @Override
    public void run(CmdContext ctx, GroupMsgEvent event, CmdArgs args) {
        if (args.isEmpty()) {
            ctx.send(list(ctx));
            return;
        }
        String raw = args.next();
        ConfigKey key = ConfigKey.find(raw);
        if (key == null) throw ctx.warn(Text.CONFIG_UNKNOWN_KEY, raw);
        if (!args.hasNext()) {
            ctx.send(key.getKey() + " = " + display(ctx, key, configService.getString(key)));
            return;
        }
        String value = args.rest();
        if ("reset".equalsIgnoreCase(value)) {
            save(key, key.getDefaultValue());
            ctx.send(Text.CONFIG_RESET, key.getKey());
            return;
        }
        save(key, value);
        ctx.send(Text.CONFIG_UPDATED, key.getKey(), display(ctx, key, configService.getString(key)));
    }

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

    private String list(CmdContext ctx) {
        StringBuilder text = new StringBuilder(ctx.text(Text.CONFIG_HEADER));
        Map<String, Config> stored = configService.storedEntries();
        for (ConfigKey key : ConfigKey.values()) {
            String value = key.valueOrDefault(stored.get(key.getKey()));
            text.append("\n").append(key.getKey()).append(" = ").append(display(ctx, key, value));
        }
        return text.toString();
    }

    private void save(ConfigKey key, String value) {
        try {
            configService.update(key, value);
        } catch (BotException e) {
            if (e.kind() == BotException.Kind.INVALID || e.kind() == BotException.Kind.NOT_FOUND) {
                throw CmdException.warn(e.getMessage());
            }
            throw e;
        }
    }

    private static String display(CmdContext ctx, ConfigKey key, String value) {
        if (key.isSecret() && value != null && !value.isBlank()) {
            return "****";
        }
        return value == null || value.isEmpty() ? ctx.text(Text.CONFIG_EMPTY) : value;
    }
}
