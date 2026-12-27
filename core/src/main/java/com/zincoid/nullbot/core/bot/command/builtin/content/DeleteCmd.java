package com.zincoid.nullbot.core.bot.command.builtin.content;

import com.zincoid.nullbot.api.cmd.Cmd;
import com.zincoid.nullbot.api.cmd.CmdArgs;
import com.zincoid.nullbot.api.cmd.CmdContext;
import com.zincoid.nullbot.api.cmd.CmdMapping;
import com.zincoid.nullbot.api.exception.BotException;
import com.zincoid.nullbot.api.i18n.CmdText;
import com.zincoid.nullbot.api.model.Access;
import com.zincoid.nullbot.api.model.Language;
import com.zincoid.nullbot.core.module.content.FileService;
import com.zincoid.nullbot.core.module.content.QuoteService;
import com.zincoid.nullbot.core.module.i18n.Text;
import com.zincoid.nullbot.spi.event.GroupMsgEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.Locale;

/**
 * 删除收藏指令：按类型与 ID 删除已收藏的媒体或语录。
 * <p>Delete-content command: deletes collected media or a quote by type and id.</p>
 */
@Slf4j
@CmdMapping({"Delete", "删除"})
@Component
@RequiredArgsConstructor
public class DeleteCmd implements Cmd {

    private final FileService fileService;
    private final QuoteService quoteService;

    @Override
    public void run(CmdContext ctx, GroupMsgEvent event, CmdArgs args) {
        String type = args.next().toLowerCase(Locale.ROOT);
        long id = args.nextLong();
        boolean quote = "quot".equals(type);
        Text deleted;
        try {
            if (quote) {
                quoteService.delete(id);
                deleted = Text.QUOTE_DELETED;
            } else {
                MediaType media = MediaType.parse(ctx, type);
                fileService.delete(id, media.type);
                deleted = media.deleted;
            }
        } catch (BotException e) {
            if (e.kind() == BotException.Kind.NOT_FOUND) {
                throw ctx.warn(quote ? CmdText.QUOTE_NOT_FOUND : Text.FILE_NOT_FOUND, id);
            }
            if (!quote && e.kind() == BotException.Kind.CONFLICT) throw ctx.warn(Text.TYPE_MISMATCH, id);
            throw e;
        }
        ctx.send(deleted, id);
        log.info("{} deleted: {}", quote ? "Quote" : "Content", id);
    }

    @Override
    public Access getAccess() {
        return Access.MANAGER;
    }

    @Override
    public String getHelp(Language language) {
        return language == Language.EN ? """
                Delete
                Deletes collected media or a quote by type and id.
                Usage: Delete <img|aud|vid|quot> <id>
                Aliases: 删除
                Access: >=1(manager)""" : """
                Delete
                按类型与 id 删除已收藏的媒体或语录。
                用法：Delete <img|aud|vid|quot> <id>
                别名：删除
                权限：>=1(manager)""";
    }
}
