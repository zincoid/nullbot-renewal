package com.zincoid.nullbot.adapter.qq;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;

/**
 * QQ 网关与 HTTP 接口共用的 JSON 编解码器。读取时忽略未知字段，写入时省略空值。
 * <p>Shares QQ JSON conventions across WebSocket and HTTP payloads.
 * Unknown fields are ignored on input and null values are omitted on output.</p>
 */
public final class QqJson {

    private static final ObjectMapper MAPPER = new ObjectMapper()
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .setSerializationInclusion(JsonInclude.Include.NON_NULL);

    private QqJson() {
    }

    /**
     * 把对象序列化为 JSON。
     * <p>Serializes an object to JSON.</p>
     *
     * @param value the object
     * @return the JSON text
     */
    public static String write(Object value) {
        try {
            return MAPPER.writeValueAsString(value);
        } catch (IOException e) {
            throw new QqException("Cannot encode QQ request", e);
        }
    }

    /**
     * 把 JSON 文本读取为指定类型。
     * <p>Reads JSON text as the given type.</p>
     *
     * @param json the JSON text
     * @param type the target type
     * @param <T>  the target type
     * @return the value, or null when the text is blank
     */
    public static <T> T read(String json, Class<T> type) {
        if (QqText.isBlank(json)) return null;
        try {
            return MAPPER.readValue(json, type);
        } catch (IOException e) {
            throw new QqException("Cannot decode QQ payload", e);
        }
    }

    /**
     * 把 JSON 树读取为指定类型。
     * <p>Reads a JSON tree as the given type.</p>
     *
     * @param node the JSON tree
     * @param type the target type
     * @param <T>  the target type
     * @return the value, or null when the tree is null
     */
    public static <T> T read(JsonNode node, Class<T> type) {
        if (node == null || node.isNull()) return null;
        try {
            return MAPPER.treeToValue(node, type);
        } catch (IOException e) {
            throw new QqException("Cannot decode QQ payload", e);
        }
    }

    /**
     * 读取原始响应树，由调用方结合 HTTP 状态和请求类型处理解析错误。
     * <p>Reads a response tree so the caller can report errors with the HTTP request context.</p>
     *
     * @param json the response body
     * @return the JSON tree
     * @throws IOException if the response cannot be parsed
     */
    public static JsonNode readTree(String json) throws IOException {
        return MAPPER.readTree(json);
    }
}
