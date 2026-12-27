package com.zincoid.nullbot.core.bot.command.builtin.content;

import com.zincoid.nullbot.api.cmd.Cmd;
import com.zincoid.nullbot.api.cmd.CmdArgs;
import com.zincoid.nullbot.api.cmd.CmdContext;
import com.zincoid.nullbot.api.cmd.CmdMapping;
import com.zincoid.nullbot.api.exception.BotException;
import com.zincoid.nullbot.api.i18n.CmdText;
import com.zincoid.nullbot.api.model.BizType;
import com.zincoid.nullbot.api.model.FileInfo;
import com.zincoid.nullbot.api.model.Language;
import com.zincoid.nullbot.api.model.QuoteInfo;
import com.zincoid.nullbot.core.module.content.FileService;
import com.zincoid.nullbot.core.module.content.QuoteService;
import com.zincoid.nullbot.core.module.i18n.Text;
import com.zincoid.nullbot.spi.event.GroupMsgEvent;
import com.zincoid.nullbot.spi.model.MsgContent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.Locale;

/**
 * 获取收藏指令：按类型与 ID 发送已收藏的媒体或语录。
 * <p>Get-content command: sends collected media or a quote by type and id.</p>
 */
@Slf4j
@CmdMapping({"Get", "获取"})
@Component
@RequiredArgsConstructor
public class GetCmd implements Cmd {

    private final FileService fileService;
    private final QuoteService quoteService;

    // ════ Run ═════════════════════

    @Override
    public void run(CmdContext ctx, GroupMsgEvent event, CmdArgs args) {
        String type = args.next().toLowerCase(Locale.ROOT);
        long id = args.nextLong();
        switch (type) {
            case "img" -> media(ctx, id, BizType.IMAGE);
            case "aud" -> media(ctx, id, BizType.AUDIO);
            case "vid" -> media(ctx, id, BizType.VIDEO);
            case "quot" -> quote(ctx, id);
            default -> throw ctx.warn(Text.UNKNOWN_TYPE, type);
        }
    }

    // ════ Helpers ═════════════════

    private void media(CmdContext ctx, long id, BizType expected) {
        FileInfo file = fileService.find(id);
        if (file == null)
            throw ctx.warn(Text.FILE_NOT_FOUND, id);
        if (file.type() != expected)
            throw ctx.warn(Text.TYPE_MISMATCH, id);
        ctx.send(content(file));
        log.info("Content sent: {}", id);
    }

    private MsgContent content(FileInfo file) {
        return switch (file.type()) {
            case IMAGE -> MsgContent.builder().image(fileService.uri(file)).build();
            case AUDIO -> MsgContent.builder().voice(fileService.uri(file)).build();
            case VIDEO -> MsgContent.builder().video(fileService.uri(file)).build();
            default -> throw BotException.internal("Not media: " + file.type());
        };
    }

    private void quote(CmdContext ctx, long id) {
        QuoteInfo quote = quoteService.find(id);
        if (quote == null)
            throw ctx.warn(CmdText.QUOTE_NOT_FOUND, id);
        ctx.send(quoteService.format(quote));
        log.info("Quote sent: {}", id);
    }

    // ════ Cmd ═════════════════════

    @Override
    public String getHelp(Language language) {
        return language == Language.EN ? """
                Get
                Sends collected media or a quote by type and id.
                Usage: Get <img|aud|vid|quot> <id>
                Aliases: 获取
                Access: >=0(normal)""" : """
                Get
                按类型与 id 发送已收藏的媒体或语录。
                用法：Get <img|aud|vid|quot> <id>
                别名：获取
                权限：>=0(normal)""";
    }
}
