package com.zincoid.nullbot.spi.model;

import com.zincoid.nullbot.spi.SpiException;

import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

/**
 * 消息内容：有序消息段列表。
 * <p>Message content: an ordered list of message segments.</p>
 *
 * @param segments the ordered message segments
 */
public record MsgContent(List<MsgSegment> segments) {

    /**
     * base64 URL 前缀。
     * <p>Prefix of a base64 URL.</p>
     */
    public static final String BASE64_PREFIX = "base64://";

    public MsgContent {
        segments = List.copyOf(segments);
    }

    /**
     * 创建仅含一个文本段的消息。
     * <p>Creates a message containing a single text segment.</p>
     *
     * @param text the message text
     * @return the text message
     */
    public static MsgContent of(String text) {
        return of(new MsgSegment.Text(text));
    }

    /**
     * 按给定顺序复制消息段。
     * <p>Copies message segments in the supplied order.</p>
     *
     * @param segments the ordered message segments
     * @return an immutable message
     */
    public static MsgContent of(MsgSegment... segments) {
        return new MsgContent(List.of(segments));
    }

    /**
     * 按给定顺序复制消息段。
     * <p>Copies message segments in the supplied order.</p>
     *
     * @param segments the ordered message segments
     * @return an immutable message
     */
    public static MsgContent of(List<MsgSegment> segments) {
        return new MsgContent(segments);
    }

    // ════ Segments ════════════════

    /**
     * 是否不含任何消息段。
     * <p>Whether the content has no message segments.</p>
     *
     * @return true when empty
     */
    public boolean isEmpty() {
        return segments.isEmpty();
    }

    /**
     * 是否包含未建模的原始段。
     * <p>Whether the content contains an unmodeled raw segment.</p>
     *
     * @return true when any raw segment is present
     */
    public boolean hasRaw() {
        return segments.stream().anyMatch(MsgSegment.Raw.class::isInstance);
    }

    /**
     * 是否提及了指定用户。
     * <p>Whether the content mentions the specified user.</p>
     *
     * @param userId the user id
     * @return true when a mention segment matches the user id
     */
    public boolean hasAt(String userId) {
        if (userId == null) return false;
        for (MsgSegment segment : segments) {
            if (segment instanceof MsgSegment.At(String id) && userId.equals(id)) return true;
        }
        return false;
    }

    /**
     * 提取消息内容中所有文本段。
     * <p>Extracts all text segments from the message content.</p>
     *
     * @return the concatenated text
     */
    public String text() {
        StringBuilder text = new StringBuilder();
        for (MsgSegment segment : segments) {
            if (segment instanceof MsgSegment.Text(String s)) {
                text.append(s);
            }
        }
        return text.toString();
    }

    /**
     * 提取消息内容中所有提及的用户 ID。
     * <p>Extracts the user ids of all mention segments.</p>
     *
     * @return the mentioned user ids, in segment order
     */
    public List<String> atIds() {
        List<String> ids = new ArrayList<>();
        for (MsgSegment segment : segments) {
            if (segment instanceof MsgSegment.At(String id)) {
                ids.add(id);
            }
        }
        return List.copyOf(ids);
    }

    /**
     * 提取回复引用的消息 ID。
     * <p>Extracts the quoted message id of the reply segment.</p>
     *
     * @return the replied message id, or null when absent
     */
    public String replyId() {
        for (MsgSegment segment : segments) {
            if (segment instanceof MsgSegment.Reply(String id)) return id;
        }
        return null;
    }

    // ════ Builder ═════════════════

    /**
     * 启动流式构建器。
     * <p>Starts a fluent builder.</p>
     *
     * @return a new message builder
     */
    public static Builder builder() {
        return new Builder();
    }

    /**
     * 流式消息构建器。
     * <p>Fluent message builder.</p>
     */
    public static final class Builder {

        private final List<MsgSegment> segments = new ArrayList<>();

        private Builder() {
        }

        /**
         * 追加文本段。
         * <p>Appends a text segment.</p>
         *
         * @param text the text content
         * @return this builder
         */
        public Builder text(String text) {
            segments.add(new MsgSegment.Text(text));
            return this;
        }

        /**
         * 追加图片段。
         * <p>Appends an image segment.</p>
         *
         * @param url the image source:
         *            local file (file:///...),
         *            base64 (base64://...),
         *            network url
         * @return this builder
         */
        public Builder image(String url) {
            segments.add(new MsgSegment.Image(url));
            return this;
        }

        /**
         * 追加 base64 图片段，自动编码字节。
         * <p>Appends a base64 image segment, encoding the given bytes.</p>
         *
         * @param bytes the raw image bytes
         * @return this builder
         */
        public Builder imageBase64(byte[] bytes) {
            if (bytes == null) throw SpiException.invalid("Missing image bytes");
            return image(BASE64_PREFIX + Base64.getEncoder().encodeToString(bytes));
        }

        /**
         * 追加已经编码的 base64 图片段。
         * <p>Appends an image segment with an already base64-encoded payload.</p>
         *
         * @param base64 the base64 payload without the prefix
         * @return this builder
         */
        public Builder imageBase64(String base64) {
            if (base64 == null) throw SpiException.invalid("Missing base64 payload");
            return image(BASE64_PREFIX + base64);
        }

        /**
         * 追加视频段。
         * <p>Appends a video segment.</p>
         *
         * @param url the video source:
         *            local file (file:///...),
         *            network url
         * @return this builder
         */
        public Builder video(String url) {
            segments.add(new MsgSegment.Video(url));
            return this;
        }

        /**
         * 追加语音段。
         * <p>Appends a voice segment.</p>
         *
         * @param url the voice source:
         *            local file (file:///...),
         *            base64 (base64://...),
         *            network url
         * @return this builder
         */
        public Builder voice(String url) {
            segments.add(new MsgSegment.Voice(url));
            return this;
        }

        /**
         * 追加提及段。
         * <p>Appends a mention segment.</p>
         *
         * @param userId the mentioned user's id
         * @return true if the message mentions the bot
         */
        public Builder at(String userId) {
            segments.add(new MsgSegment.At(userId));
            return this;
        }

        /**
         * 追加回复段。
         * <p>Appends a reply segment.</p>
         *
         * @param messageId the quoted message id
         * @return this builder
         */
        public Builder reply(String messageId) {
            segments.add(new MsgSegment.Reply(messageId));
            return this;
        }

        /**
         * 追加表情段。
         * <p>Appends a face segment.</p>
         *
         * @param id the face id
         * @return this builder
         */
        public Builder face(String id) {
            segments.add(new MsgSegment.Face(id));
            return this;
        }

        /**
         * 构建消息内容。
         * <p>Builds the message content.</p>
         *
         * @return a snapshot of the accumulated segments
         */
        public MsgContent build() {
            return new MsgContent(segments);
        }
    }
}
