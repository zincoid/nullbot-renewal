package com.zincoid.nullbot.core.bot.command.builtin.content;

import com.zincoid.nullbot.api.cmd.Cmd;
import com.zincoid.nullbot.api.cmd.CmdArgs;
import com.zincoid.nullbot.api.cmd.CmdContext;
import com.zincoid.nullbot.api.model.Access;
import com.zincoid.nullbot.api.model.FileInfo;
import com.zincoid.nullbot.core.module.content.FileService;
import com.zincoid.nullbot.spi.event.GroupMsgEvent;
import lombok.extern.slf4j.Slf4j;

/**
 * 随机媒体指令基类：从指定收藏中随机发送一个文件。
 * <p>Base of random media commands: sends a random file from the given collection.</p>
 */
@Slf4j
abstract class RandCmd implements Cmd {

    private final FileService fileService;
    private final MediaType media;

    RandCmd(FileService fileService, MediaType media) {
        this.fileService = fileService;
        this.media = media;
    }

    @Override
    public void run(CmdContext ctx, GroupMsgEvent event, CmdArgs args) {
        FileInfo file = fileService.random(media.type);
        if (file == null) throw ctx.info(media.empty);
        ctx.send(media.content(fileService.uri(file)));
        log.info("Media sent: {}", file.id());
    }

    @Override
    public Access getAccess() {
        return Access.RESTRICTED;
    }
}
