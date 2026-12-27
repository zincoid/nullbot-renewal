package com.zincoid.nullbot.core.bot.command.builtin.content;

import com.zincoid.nullbot.api.cmd.CmdContext;
import com.zincoid.nullbot.api.i18n.CmdText;
import com.zincoid.nullbot.api.i18n.LocalizedText;
import com.zincoid.nullbot.api.model.BizType;
import com.zincoid.nullbot.core.module.i18n.Text;
import com.zincoid.nullbot.spi.model.MsgContent;
import lombok.RequiredArgsConstructor;

/**
 * 收藏指令支持的媒体类型、消息段和提示文案。
 * <p>Maps collection command arguments to media segments and localized replies.</p>
 */
@RequiredArgsConstructor
enum MediaType {

    IMAGE(BizType.IMAGE, CmdText.NO_IMAGES, Text.IMAGE_DELETED),
    AUDIO(BizType.AUDIO, Text.NO_AUDIOS, Text.AUDIO_DELETED),
    VIDEO(BizType.VIDEO, Text.NO_VIDEOS, Text.VIDEO_DELETED);

    final BizType type;
    final LocalizedText empty;
    final Text deleted;

    static MediaType parse(CmdContext ctx, String argument) {
        return switch (argument) {
            case "img" -> IMAGE;
            case "aud" -> AUDIO;
            case "vid" -> VIDEO;
            default -> throw ctx.warn(Text.UNKNOWN_TYPE, argument);
        };
    }

    MsgContent content(String uri) {
        return switch (this) {
            case IMAGE -> MsgContent.builder().image(uri).build();
            case AUDIO -> MsgContent.builder().voice(uri).build();
            case VIDEO -> MsgContent.builder().video(uri).build();
        };
    }
}
