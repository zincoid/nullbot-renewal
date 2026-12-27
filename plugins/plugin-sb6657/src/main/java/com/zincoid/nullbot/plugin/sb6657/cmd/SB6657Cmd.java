package com.zincoid.nullbot.plugin.sb6657.cmd;

import com.zincoid.nullbot.core.bot.cmd.Cmd;
import com.zincoid.nullbot.core.bot.cmd.CmdArgs;
import com.zincoid.nullbot.core.bot.cmd.CmdContext;
import com.zincoid.nullbot.core.bot.cmd.CmdMapping;
import com.zincoid.nullbot.core.platform.persistence.enums.Language;
import com.zincoid.nullbot.plugin.sb6657.service.SB6657Exception;
import com.zincoid.nullbot.plugin.sb6657.service.SB6657Service;
import com.zincoid.nullbot.plugin.sb6657.service.SB6657Service.Meme;
import com.zincoid.nullbot.spi.event.GroupMsgEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * SB6657 指令：从接口随机获取一条玩机器烂梗并发送。
 * <p>SB6657 command: fetches a random 玩机器 meme from the API and sends it.</p>
 */
@Slf4j
@CmdMapping({"SB6657", "6657", "玩机器", "玩机器烂梗"})
@RequiredArgsConstructor
public class SB6657Cmd implements Cmd {

    private final SB6657Service service;

    @Override
    public void run(CmdContext ctx, GroupMsgEvent event, CmdArgs args) {
        Meme meme;
        try {
            meme = service.random();
        } catch (SB6657Exception e) {
            log.warn("SB6657 request failed", e);
            throw ctx.warn(Thread.currentThread().isInterrupted()
                    ? SB6657Text.INTERRUPTED
                    : SB6657Text.REQUEST_FAILED);
        }
        ctx.send(meme.barrage());
        log.info("SB6657 sent: id={}", meme.id());
    }

    @Override
    public String getHelp(Language language) {
        return language == Language.EN ? """
                SB6657
                Sends a random 玩机器 meme.
                Usage: SB6657
                Aliases: 6657/玩机器/玩机器烂梗
                Access: >=0(normal)""" : """
                SB6657
                随机发送一条玩机器烂梗。
                用法：SB6657
                别名：6657/玩机器/玩机器烂梗
                权限：>=0(normal)""";
    }
}
