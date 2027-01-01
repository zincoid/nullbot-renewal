package com.zincoid.nullbot.adapter.qq;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;

/**
 * 用平台消息 ID 的 SHA-256 摘要生成稳定的短 ID，适配数据库的 64 字符限制。
 * <p>Derives a stable id from the platform id using SHA-256 to fit the 64-character database limit.</p>
 */
public final class QqIds {

    private QqIds() {
    }

    /**
     * 生成稳定的内部消息 ID。
     * <p>Builds a stable internal message id.</p>
     *
     * @param messageId the platform message id
     * @return the short message id, at most 64 characters
     */
    public static String shortId(String messageId) {
        if (messageId == null || messageId.isBlank()) {
            throw new QqException("Missing QQ message id");
        }
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(messageId.getBytes(StandardCharsets.UTF_8));
            return "q" + Base64.getUrlEncoder().withoutPadding().encodeToString(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new QqException("SHA-256 unavailable", e);
        }
    }
}
