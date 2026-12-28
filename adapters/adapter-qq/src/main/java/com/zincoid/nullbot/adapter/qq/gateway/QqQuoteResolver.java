package com.zincoid.nullbot.adapter.qq.gateway;

import com.fasterxml.jackson.databind.JsonNode;
import com.zincoid.nullbot.adapter.qq.QqJson;
import com.zincoid.nullbot.adapter.qq.QqMessageIndex;
import com.zincoid.nullbot.adapter.qq.QqTarget;
import com.zincoid.nullbot.adapter.qq.QqText;
import com.zincoid.nullbot.adapter.qq.model.QqModels;
import com.zincoid.nullbot.spi.model.MsgContent;
import com.zincoid.nullbot.spi.model.MsgDetail;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * 优先从消息索引读取引用消息，未命中时解析事件内联的 {@code msg_elements}。
 * <p>Resolves quotes from the message index first, falling back to inline {@code msg_elements}.</p>
 */
@Component
@RequiredArgsConstructor
public class QqQuoteResolver {

    private static final int QUOTE_MESSAGE_TYPE = 103;
    private static final int MAX_DEPTH = 4;
    private static final String UNKNOWN_USER = "quoted";

    private final QqMessageIndex index;

    // ════ Resolve ═════════════════

    /**
     * 解析一条被引用消息，并将内联解析的结果写入索引。
     * <p>Resolves a quoted message and records inline results in the index.</p>
     *
     * @param scene       the message scene
     * @param elements    the inline message elements
     * @param messageType the event message type
     * @param currentId   the current platform message id
     * @param target      the target conversation
     * @param selfId      the bot id
     * @return the quoted message, or null when the event has no quote
     */
    public QqQuote resolve(
            JsonNode scene, JsonNode elements, Integer messageType,
            String currentId, QqTarget target, String selfId) {
        String referenceIndex = QqScenes.refIndex(scene);
        if (referenceIndex == null && (messageType == null || messageType != QUOTE_MESSAGE_TYPE)) {
            return null;
        }
        if (!QqText.isBlank(referenceIndex) && referenceIndex.equals(QqScenes.selfIndex(scene))) {
            return null;
        }
        MsgDetail cached = index.detailByIndex(referenceIndex, target);
        if (cached != null) return QqQuote.of(referenceIndex, cached);
        QqQuote quote = parse(elements, referenceIndex, currentId, selfId);
        if (quote == null) return null;
        index.rememberQuoted(quote.actualId(), target, quote.detail());
        String userId = quote.detail().userId();
        if (!QqText.isBlank(userId) && !UNKNOWN_USER.equals(userId)) {
            index.rememberUser(userId, quote.detail().nickname());
        }
        return quote;
    }

    // ════ Parse ═══════════════════

    private static QqQuote parse(JsonNode elements, String referenceIndex, String currentId, String selfId) {
        if (elements == null || !elements.isArray() || elements.isEmpty()) return null;
        JsonNode element = quoteElement(elements, referenceIndex);
        if (element == null) return null;
        String elementIdx = element.path("msg_idx").asText(null);
        String actualId = QqText.isBlank(referenceIndex)
                ? (QqText.isBlank(elementIdx) ? currentId + ":quote" : elementIdx)
                : referenceIndex;
        String text = element.path("content").asText("");
        List<QqModels.Attachment> attachments = attachmentsOf(element.get("attachments"));
        MsgContent content = QqMapper.quotedContent(text, attachments, selfId);
        if (content.isEmpty()) return null;
        QqModels.Author author = QqJson.read(element.get("author"), QqModels.Author.class);
        if (author == null) {
            JsonNode container = quoteContainer(elements, 0);
            if (container != null) {
                author = QqJson.read(container.get("author"), QqModels.Author.class);
            }
        }
        String userId = author == null ? "" : QqText.firstNonBlank(
                author.memberOpenid(), QqText.firstNonBlank(author.userOpenid(), author.id()));
        if (QqText.isBlank(userId)) {
            userId = UNKNOWN_USER;
        }
        String nickname = author == null ? userId : QqText.firstNonBlank(author.username(), userId);
        return QqQuote.of(actualId, new MsgDetail(null, userId, nickname, content));
    }

    // ════ Elements ════════════════

    // 引用的消息可能嵌在 message_type=103 容器里，不能直接取第一个元素。
    private static JsonNode quoteElement(JsonNode elements, String referenceIndex) {
        JsonNode matched = byIndex(elements, referenceIndex, 0);
        if (matched != null) return matched;
        JsonNode quote = quoteContainer(elements, 0);
        if (quote == null) return null;
        JsonNode nested = byIndex(quote.get("msg_elements"), referenceIndex, 0);
        if (hasContent(nested)) return nested;
        JsonNode content = firstContent(quote.get("msg_elements"), 0);
        return content != null ? content : (hasContent(quote) ? quote : null);
    }

    private static JsonNode byIndex(JsonNode elements, String referenceIndex, int depth) {
        if (QqText.isBlank(referenceIndex) || elements == null || !elements.isArray() || depth >= MAX_DEPTH) {
            return null;
        }
        for (JsonNode element : elements) {
            if (referenceIndex.equals(element.path("msg_idx").asText(null))) return element;
            JsonNode nested = byIndex(element.get("msg_elements"), referenceIndex, depth + 1);
            if (nested != null) return nested;
        }
        return null;
    }

    private static JsonNode quoteContainer(JsonNode elements, int depth) {
        if (elements == null || !elements.isArray() || depth >= MAX_DEPTH) return null;
        for (JsonNode element : elements) {
            if (element.path("message_type").asInt(0) == QUOTE_MESSAGE_TYPE) return element;
            JsonNode nested = quoteContainer(element.get("msg_elements"), depth + 1);
            if (nested != null) return nested;
        }
        return null;
    }

    private static JsonNode firstContent(JsonNode elements, int depth) {
        if (elements == null || !elements.isArray() || depth >= MAX_DEPTH) return null;
        for (JsonNode element : elements) {
            if (hasContent(element)) return element;
            JsonNode nested = firstContent(element.get("msg_elements"), depth + 1);
            if (nested != null) return nested;
        }
        return null;
    }

    private static boolean hasContent(JsonNode element) {
        if (element == null) return false;
        if (!element.path("content").asText("").isBlank()) return true;
        JsonNode attachments = element.get("attachments");
        return attachments != null && attachments.isArray() && !attachments.isEmpty();
    }

    private static List<QqModels.Attachment> attachmentsOf(JsonNode node) {
        if (node == null || !node.isArray()) return List.of();
        List<QqModels.Attachment> list = new ArrayList<>();
        for (JsonNode item : node) {
            QqModels.Attachment attachment = QqJson.read(item, QqModels.Attachment.class);
            if (attachment != null) {
                list.add(attachment);
            }
        }
        return list;
    }
}
