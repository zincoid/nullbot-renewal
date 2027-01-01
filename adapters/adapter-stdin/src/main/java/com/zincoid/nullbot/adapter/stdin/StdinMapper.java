package com.zincoid.nullbot.adapter.stdin;

import com.zincoid.nullbot.spi.model.MsgContent;
import com.zincoid.nullbot.spi.model.MsgSegment;

import java.util.stream.Collectors;

/**
 * 在终端文本与 SPI 消息内容之间互转。
 * <p>Converts between terminal text and SPI message content.</p>
 */
public final class StdinMapper {

    private StdinMapper() {
    }

    /**
     * 依次拼接消息段，用可读标记表示媒体、引用和表情。
     * <p>Joins segments with readable markers for media, replies and faces.</p>
     *
     * @param content the outbound message
     * @return the terminal representation
     */
    public static String toStdin(MsgContent content) {
        return content.segments().stream()
                .map(segment -> switch (segment) {
                    case MsgSegment.Text s -> s.text();
                    case MsgSegment.Image s -> "[image " + s.url() + "]";
                    case MsgSegment.Video s -> "[video " + s.url() + "]";
                    case MsgSegment.Voice s -> "[voice " + s.url() + "]";
                    case MsgSegment.At s -> "@" + s.userId();
                    case MsgSegment.Reply s -> "[reply " + s.messageId() + "]";
                    case MsgSegment.Face s -> "[face " + s.id() + "]";
                    case MsgSegment.Raw s -> "[" + s.type() + "]";
                })
                .collect(Collectors.joining());
    }

    /**
     * 将终端输入作为纯文本，不反向解析输出标记。
     * <p>Treats terminal input as plain text without interpreting display markers.</p>
     *
     * @param text the input text
     * @return a text message
     */
    public static MsgContent fromStdin(String text) {
        return MsgContent.of(text);
    }
}
