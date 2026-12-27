package com.zincoid.nullbot.core.bot.command.builtin.content;

import com.zincoid.nullbot.api.cmd.Cmd;
import com.zincoid.nullbot.api.cmd.CmdArgs;
import com.zincoid.nullbot.api.cmd.CmdContext;
import com.zincoid.nullbot.api.exception.BotException;
import com.zincoid.nullbot.api.i18n.LocalizedText;
import com.zincoid.nullbot.api.model.Access;
import com.zincoid.nullbot.api.model.BizType;
import com.zincoid.nullbot.api.model.FileInfo;
import com.zincoid.nullbot.core.module.content.FileService;
import com.zincoid.nullbot.spi.event.GroupMsgEvent;
import com.zincoid.nullbot.spi.model.MsgContent;
import lombok.extern.slf4j.Slf4j;

/**
 * 随机媒体指令基类：从指定收藏中随机发送一个文件。
 * <p>Base of random media commands: sends a random file from the given collection.</p>
 */
@Slf4j
abstract class RandCmd implements Cmd {

    protected final FileService fileService;
    private final BizType type;
    private final LocalizedText emptyText;

    protected RandCmd(FileService fileService, BizType type, LocalizedText emptyText) {
        this.fileService = fileService;
        this.type = type;
        this.emptyText = emptyText;
    }

    // ════ Run ═════════════════════

    @Override
    public void run(CmdContext ctx, GroupMsgEvent event, CmdArgs args) {
        FileInfo file = fileService.random(type);
        if (file == null) throw ctx.info(emptyText);
        ctx.send(content(file));
        log.info("Media sent: {}", file.id());
    }

    // ════ Cmd ═════════════════════

    @Override
    public Access getAccess() {
        return Access.RESTRICTED;
    }

    // ════ Helpers ═════════════════

    private MsgContent content(FileInfo file) {
        return switch (file.type()) {
            case IMAGE -> MsgContent.builder().image(fileService.uri(file)).build();
            case AUDIO -> MsgContent.builder().voice(fileService.uri(file)).build();
            case VIDEO -> MsgContent.builder().video(fileService.uri(file)).build();
            default -> throw BotException.internal("Not media: " + file.type());
        };
    }
}
