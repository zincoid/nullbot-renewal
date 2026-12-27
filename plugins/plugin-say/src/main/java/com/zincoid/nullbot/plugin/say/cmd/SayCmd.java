package com.zincoid.nullbot.plugin.say.cmd;

import com.zincoid.nullbot.api.cmd.Cmd;
import com.zincoid.nullbot.api.cmd.CmdArgs;
import com.zincoid.nullbot.api.cmd.CmdContext;
import com.zincoid.nullbot.api.cmd.CmdMapping;
import com.zincoid.nullbot.api.i18n.CmdText;
import com.zincoid.nullbot.api.model.Language;
import com.zincoid.nullbot.core.module.common.QuoteService;
import com.zincoid.nullbot.core.module.i18n.Text;
import com.zincoid.nullbot.core.module.render.PluginRenderer;
import com.zincoid.nullbot.core.platform.persistence.po.Quote;
import com.zincoid.nullbot.plugin.say.render.QuoteCard;
import com.zincoid.nullbot.plugin.say.service.AvatarService;
import com.zincoid.nullbot.spi.event.GroupMsgEvent;
import com.zincoid.nullbot.spi.model.MsgContent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 语录图片指令：随机抽一条语录，左侧头像渐隐，右侧渲染语录。
 * <p>Say command: draws a random quote with the author avatar fading on the left and the quote on the right.</p>
 */
@Slf4j
@CmdMapping({"Say", "说"})
@RequiredArgsConstructor
public class SayCmd implements Cmd {

    private final QuoteService quotes;
    private final PluginRenderer renderer;
    private final AvatarService avatars;

    // ════ Run ═════════════════════

    @Override
    public void run(CmdContext ctx, GroupMsgEvent event, CmdArgs args) {
        Quote quote = quote(ctx, event.content(), args);
        String avatar = avatars.dataUri(ctx.client(), quote.getUserId());
        byte[] png = QuoteCard.render(renderer, quote, avatar);
        ctx.send(MsgContent.builder().imageBase64(png).build());
        log.info("Say sent: quote={}", quote.getId());
    }

    // ════ Helpers ═════════════════

    private Quote quote(CmdContext ctx, MsgContent content, CmdArgs args) {
        if (args.hasOpt("id", "i")) {
            long id = quoteId(ctx, args);
            Quote quote = quotes.getById(id);
            if (quote == null) throw ctx.info(Text.QUOTE_NOT_FOUND, id);
            return quote;
        }
        String userId = content.atIds().stream().findFirst().orElse(null);
        if (userId == null && args.hasNext()) userId = args.next();
        Quote quote = userId == null
                ? quotes.random()
                : quotes.random(userId);
        if (quote == null) throw ctx.info(Text.NO_QUOTES);
        return quote;
    }

    private static long quoteId(CmdContext ctx, CmdArgs args) {
        String value = args.getOpt("id", "i", "");
        if ("true".equals(value)) value = args.next("");
        if (value.isBlank()) throw ctx.warn(CmdText.ARG_MISSING);
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException ignored) {
            throw ctx.warn(CmdText.ARG_MALFORMED);
        }
    }

    // ════ Cmd ═════════════════════

    @Override
    public String getHelp(Language language) {
        return language == Language.EN ? """
                Say
                Renders a random quote card.
                Usage: Say [user id | @user]
                       Say [--id=<quote id> | -i=<quote id>]
                Aliases: 说
                Access: >=0(normal)""" : """
                Say
                随机渲染一条语录卡片。
                用法：Say [用户ID | @用户]
                      Say [--id=语录ID | -i=语录ID]
                别名：说
                权限：>=0(normal)""";
    }
}
