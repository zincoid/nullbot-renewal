package com.zincoid.nullbot.plugin.hello.cmd;

import com.zincoid.nullbot.core.bot.cmd.Cmd;
import com.zincoid.nullbot.core.bot.cmd.CmdArgs;
import com.zincoid.nullbot.core.bot.cmd.CmdContext;
import com.zincoid.nullbot.core.bot.cmd.CmdMapping;
import com.zincoid.nullbot.core.bot.plugin.PluginConfigProperties;
import com.zincoid.nullbot.core.module.render.PluginRenderer;
import com.zincoid.nullbot.core.platform.persistence.enums.Language;
import com.zincoid.nullbot.spi.event.GroupMsgEvent;
import com.zincoid.nullbot.spi.model.MsgContent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.util.Map;

/**
 * 示例指令：回复配置项，或渲染图片卡片。
 * <p>Sample command replying with a config entry, or rendering an image card.</p>
 */
@Slf4j
@CmdMapping({"Hello", "你好"})
@RequiredArgsConstructor
public class HelloCmd implements Cmd {

    private final PluginConfigProperties properties;
    private final PluginRenderer renderer;
    private final String subtitle;

    @Override
    public void run(CmdContext ctx, GroupMsgEvent event, CmdArgs args) {
        log.info("Hello plugin!");
        if (args.hasOpt("image", "i")) {
            sendCard(ctx);
        } else {
            ctx.send(HelloText.GREETING, properties.get("hello.data", "hello-plugin-default"));
        }
    }

    private void sendCard(CmdContext ctx) {
        byte[] png = renderer.template("hello.jte", Map.of(
                "title", ctx.text(HelloText.CARD_TITLE),
                "subtitle", subtitle,
                "english", ctx.language() == Language.EN
        ));
        ctx.send(MsgContent.builder().imageBase64(png).build());
        log.info("Hello image sent: bytes={}", png.length);
    }

    @Override
    public String getHelp(Language language) {
        return HelloText.HELP.of(language);
    }
}
