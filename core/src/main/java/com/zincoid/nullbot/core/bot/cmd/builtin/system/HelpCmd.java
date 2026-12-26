package com.zincoid.nullbot.core.bot.cmd.builtin.system;

import com.zincoid.nullbot.core.bot.BotCatalog;
import com.zincoid.nullbot.core.bot.cmd.Cmd;
import com.zincoid.nullbot.core.bot.cmd.CmdArgs;
import com.zincoid.nullbot.core.bot.cmd.CmdContext;
import com.zincoid.nullbot.core.bot.cmd.CmdMapping;
import com.zincoid.nullbot.spi.event.GroupMsgEvent;
import com.zincoid.nullbot.spi.event.PrivateMsgEvent;
import com.zincoid.nullbot.spi.model.MsgContent;
import com.zincoid.nullbot.core.module.config.Conf;
import com.zincoid.nullbot.core.module.config.ConfigService;
import com.zincoid.nullbot.core.module.i18n.Text;
import com.zincoid.nullbot.core.module.render.RenderService;
import com.zincoid.nullbot.core.platform.persistence.enums.Access;
import com.zincoid.nullbot.core.platform.persistence.enums.Language;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

/**
 * 帮助指令：群聊展示指令与插件，私聊说明 AI 对话和可用指令。
 * <p>Lists commands and plugins in groups and explains AI chat and available commands in private messages.</p>
 */
@Slf4j
@CmdMapping({"Help", "帮助"})
@Component
@RequiredArgsConstructor
public class HelpCmd implements Cmd {

    private final BotCatalog catalog;
    private final RenderService renderService;
    private final ConfigService configService;

    // ════ Run ═════════════════════

    @Override
    public void run(CmdContext ctx, GroupMsgEvent event, CmdArgs args) {
        String opt = args.getOpt("plugin", "p", null);
        if (opt != null) {
            String name = "true".equals(opt) ? args.next("") : opt;
            if (name.isBlank())
                throw ctx.warn(Text.HELP_PLUGIN_MISSING);
            List<String> names = catalog.pluginCommands(name)
                    .orElseThrow(() -> ctx.warn(Text.HELP_PLUGIN_NOT_FOUND, name));
            sendImage(ctx, "PLUGIN", name, names, "", "", "");
            log.info("Help sent: plugin={}, {} commands", name, names.size());
            return;
        }
        List<String> builtins = catalog.builtinCommands();
        List<String> plugins = catalog.pluginIds();
        String pluginIds = plugins.isEmpty()
                ? Text.HELP_NONE.of(ctx.language())
                : String.join(", ", plugins);
        String hint = Text.HELP_PLUGIN_HINT.of(ctx.language());
        sendImage(ctx, "HELP", "BUILT-IN COMMANDS", builtins, "PLUGINS", pluginIds, hint);
        log.info("Help sent: {} built-in commands, {} plugins", builtins.size(), plugins.size());
    }

    @Override
    public void run(CmdContext ctx, PrivateMsgEvent event, CmdArgs args) {
        String help = ctx.language() == Language.EN ? """
                With private AI chat enabled, send a message to start chatting.

                %1$sHelp — Show this guide
                %1$sEcho <text> — Repeat your text
                %1$sInfo — Show bot version and system information
                %1$sUsage — Show your total command count

                %1$sPrompt -v — View your current prompt
                %1$sPrompt -s <text> — Set your prompt
                %1$sPrompt -r — Restore the default prompt

                Setting or resetting your prompt clears this chat's history.""" : """
                开启私聊 AI 后，直接发消息即可对话。

                %1$sHelp  查看此帮助
                %1$sEcho <文本>  原样回复文本
                %1$sInfo  查看机器人版本和运行环境
                %1$sUsage  查看个人累计指令使用次数

                %1$sPrompt -v  查看当前提示词
                %1$sPrompt -s <文本>  设置个人提示词
                %1$sPrompt -r  恢复默认提示词

                设置或重置提示词会清空当前私聊历史。""";
        ctx.send(help.formatted(configService.getString(Conf.CMD_PREFIX)));
    }

    private void sendImage(CmdContext ctx, String heading, String title,
                           List<String> names, String footerLabel, String footer, String hint) {
        int rows = Math.max(1, (names.size() + 3) / 4);
        int height = 170 + rows * 26 + (footer.isBlank() ? 20 : 70);
        byte[] png = renderService.template("help.jte", Map.of(
                "heading", heading,
                "title", title,
                "count", names.size() + (names.size() == 1 ? " COMMAND" : " COMMANDS"),
                "tip", Text.HELP_DETAIL.of(ctx.language()),
                "names", names,
                "rows", rows,
                "height", height,
                "footerLabel", footerLabel,
                "footer", footer,
                "hint", hint
        ));
        ctx.send(MsgContent.builder().imageBase64(png).build());
    }

    // ════ Cmd ═════════════════════

    @Override
    public Access getAccess() {
        return Access.RESTRICTED;
    }

    @Override
    public String getHelp(Language language) {
        return language == Language.EN ? """
                Help
                Lists built-in commands and loaded plugins, or the commands of one loaded plugin.
                Usage: Help [-p=<plugin> | --plugin=<plugin>]
                Aliases: 帮助
                Access: >=-1(restricted)""" : """
                Help
                列出内置指令与已加载插件；指定插件时列出该插件的指令。
                用法：Help [-p=插件名 | --plugin=插件名]
                别名：帮助
                权限：>=-1(restricted)""";
    }
}
