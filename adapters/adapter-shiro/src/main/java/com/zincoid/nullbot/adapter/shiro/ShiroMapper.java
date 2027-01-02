package com.zincoid.nullbot.adapter.shiro;

import com.mikuac.shiro.enums.MsgTypeEnum;
import com.mikuac.shiro.model.ArrayMsg;
import com.zincoid.nullbot.spi.SpiException;
import com.zincoid.nullbot.spi.model.MsgContent;
import com.zincoid.nullbot.spi.model.MsgSegment;
import lombok.extern.slf4j.Slf4j;

import java.util.List;
import java.util.Map;

/**
 * 在 SPI 与 Shiro 消息段之间转换，无法解析的入站段保留原始内容。
 * <p>Converts between SPI and Shiro segments and preserves unrecognized inbound segments as raw data.
 */
@Slf4j
public final class ShiroMapper {

    private ShiroMapper() {
    }

    /**
     * 按原顺序转换出站消息的全部消息段。
     * <p>Converts outbound segments in their original order.
     *
     * @param content the outbound message
     * @return the Shiro segments
     * @throws SpiException if the message contains a raw segment
     */
    public static List<ArrayMsg> toShiro(MsgContent content) {
        return content.segments().stream().map(ShiroMapper::toShiro).toList();
    }

    /**
     * 将一个可发送的消息段编码为 Shiro 格式。
     * <p>Encodes a sendable segment in Shiro format.
     *
     * @param segment the outbound segment
     * @return the encoded segment
     * @throws SpiException if the segment is raw
     */
    public static ArrayMsg toShiro(MsgSegment segment) {
        return switch (segment) {
            case MsgSegment.Text s -> new ArrayMsg().setType(MsgTypeEnum.text)
                    .setData(Map.of("text", s.text()));
            case MsgSegment.Image s -> new ArrayMsg().setType(MsgTypeEnum.image)
                    .setData(Map.of("file", s.url()));
            case MsgSegment.Video s -> new ArrayMsg().setType(MsgTypeEnum.video)
                    .setData(Map.of("file", s.url()));
            case MsgSegment.Voice s -> new ArrayMsg().setType(MsgTypeEnum.record)
                    .setData(Map.of("file", s.url()));
            case MsgSegment.At s -> new ArrayMsg().setType(MsgTypeEnum.at)
                    .setData(Map.of("qq", s.userId()));
            case MsgSegment.Reply s -> new ArrayMsg().setType(MsgTypeEnum.reply)
                    .setData(Map.of("id", s.messageId()));
            case MsgSegment.Face s -> new ArrayMsg().setType(MsgTypeEnum.face)
                    .setData(Map.of("id", s.id()));
            case MsgSegment.Raw s -> throw SpiException.invalid(
                    "Raw message segment is not sendable: " + s.type());
        };
    }

    /**
     * 按接收顺序组装入站消息。
     * <p>Assembles inbound segments in the order received.
     *
     * @param messages the Shiro segments
     * @return the SPI message content
     */
    public static MsgContent fromShiro(List<ArrayMsg> messages) {
        return MsgContent.of(messages.stream().map(ShiroMapper::fromShiro).toList());
    }

    /**
     * 解析单个入站消息段，遇到未知类型或缺失字段时保留原始段。
     * <p>Decodes one segment and falls back to raw data for unknown types or missing fields.
     *
     * @param msg the inbound Shiro segment
     * @return the decoded or raw segment
     */
    public static MsgSegment fromShiro(ArrayMsg msg) {
        try {
            return switch (msg.getType()) {
                case text -> new MsgSegment.Text(
                        requiredString(msg, "text"));
                case image -> new MsgSegment.Image(
                        requiredString(msg, "url"), optionalString(msg, "file"));
                case video -> new MsgSegment.Video(
                        requiredString(msg, "url"), optionalString(msg, "file"));
                case record -> new MsgSegment.Voice(
                        requiredString(msg, "url"), optionalString(msg, "file"));
                case at -> new MsgSegment.At(
                        requiredString(msg, "qq"));
                case reply -> new MsgSegment.Reply(
                        requiredString(msg, "id"));
                case face -> new MsgSegment.Face(
                        requiredString(msg, "id"));
                default -> toRaw(msg);
            };
        } catch (SpiException e) {
            log.warn("Malformed segment degraded to raw: {}", e.getMessage());
            return toRaw(msg);
        }
    }

    private static String requiredString(ArrayMsg msg, String key) {
        if (msg.getData() == null || !msg.getData().has(key)) {
            throw SpiException.invalid("Missing key: " + key + " in " + msg.getRawType());
        }
        String value = msg.getStringData(key);
        if (value == null || value.isEmpty()) {
            throw SpiException.invalid("Empty value: " + key + " in " + msg.getRawType());
        }
        return value;
    }

    private static String optionalString(ArrayMsg msg, String key) {
        if (msg.getData() == null) return null;
        String value = msg.getStringData(key);
        return value == null || value.isEmpty() ? null : value;
    }

    private static MsgSegment.Raw toRaw(ArrayMsg msg) {
        String type = msg.getRawType();
        String data = msg.getData() == null ? null : msg.toCQCode();
        return new MsgSegment.Raw(type == null ? "unknown" : type, data);
    }
}
