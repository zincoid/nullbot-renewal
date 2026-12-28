package com.zincoid.nullbot.adapter.qq.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.zincoid.nullbot.adapter.qq.QqException;
import com.zincoid.nullbot.adapter.qq.QqJson;
import com.zincoid.nullbot.adapter.qq.QqProperties;
import com.zincoid.nullbot.adapter.qq.QqText;
import com.zincoid.nullbot.adapter.qq.model.QqModels;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;

/**
 * 处理 QQ HTTP 请求、访问令牌刷新、错误响应和媒体下载。
 * <p>Handles QQ HTTP requests, access token refresh, error responses, and media downloads.</p>
 */
@Slf4j
@Component
public class QqHttpClient {

    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(10);
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(30);
    private static final int TOKEN_MARGIN_SECONDS = 60;

    private final QqProperties properties;
    private final HttpClient http;

    private volatile Token token;

    /**
     * 创建 HTTP 客户端。
     * <p>Creates the HTTP client.</p>
     *
     * @param properties the adapter properties
     */
    public QqHttpClient(QqProperties properties) {
        this.properties = properties;
        this.http = HttpClient.newBuilder()
                .connectTimeout(CONNECT_TIMEOUT)
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
    }

    // ════ Token ═══════════════════

    /**
     * 返回有效的 access token，必要时刷新。
     * <p>Returns a valid access token, refreshing it when needed.</p>
     *
     * @return the access token
     */
    public String token() {
        Token current = token;
        if (current != null && Instant.now().isBefore(current.expiresAt())) return current.value();
        synchronized (this) {
            current = token;
            if (current != null && Instant.now().isBefore(current.expiresAt())) return current.value();
            Token refreshed = refreshToken();
            token = refreshed;
            log.info("QQ access token refreshed");
            return refreshed.value();
        }
    }

    /**
     * 丢弃当前 access token。
     * <p>Discards the current access token.</p>
     */
    public void invalidateToken() {
        token = null;
    }

    // ════ Requests ════════════════

    /**
     * 发送 GET 请求并解析响应。
     * <p>Sends a GET request and parses the response.</p>
     *
     * @param path the API path
     * @param type the response type, or null to ignore the body
     * @param <T>  the response type
     * @return the parsed response, or null
     */
    public <T> T get(String path, Class<T> type) {
        return parse(send("GET", path, null), type);
    }

    /**
     * 发送 POST 请求并解析响应。
     * <p>Sends a POST request and parses the response.</p>
     *
     * @param path the API path
     * @param body the request body
     * @param type the response type, or null to ignore the body
     * @param <T>  the response type
     * @return the parsed response, or null
     */
    public <T> T post(String path, Object body, Class<T> type) {
        return parse(send("POST", path, body), type);
    }

    /**
     * 发送 DELETE 请求。
     * <p>Sends a DELETE request.</p>
     *
     * @param path the API path
     */
    public void delete(String path) {
        send("DELETE", path, null);
    }

    /**
     * 下载远程资源，超过上限时失败。
     * <p>Downloads a remote resource and fails when the limit is exceeded.</p>
     *
     * @param url      the resource URL
     * @param maxBytes the maximum accepted size
     * @return the bytes
     */
    public byte[] download(String url, int maxBytes) {
        URI uri;
        try {
            uri = URI.create(url);
        } catch (IllegalArgumentException e) {
            throw new QqException("Malformed QQ media url: " + url, e);
        }
        if (!"http".equalsIgnoreCase(uri.getScheme()) && !"https".equalsIgnoreCase(uri.getScheme())) {
            throw new QqException("Unsupported QQ media url: " + url);
        }
        HttpRequest request = HttpRequest.newBuilder(uri)
                .timeout(REQUEST_TIMEOUT)
                .GET()
                .build();
        try {
            HttpResponse<InputStream> response = http.send(request,
                    HttpResponse.BodyHandlers.ofInputStream());
            try (InputStream input = response.body()) {
                if (response.statusCode() < 200 || response.statusCode() >= 300) {
                    throw new QqException(response.statusCode(), 0, "QQ media download failed");
                }
                byte[] bytes = input.readNBytes(maxBytes + 1);
                if (bytes.length > maxBytes) {
                    throw new QqException("QQ media exceeds " + maxBytes + " bytes");
                }
                return bytes;
            }
        } catch (IOException e) {
            throw new QqException("QQ media download failed", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new QqException("QQ media download interrupted", e);
        }
    }

    // ════ Transport ═══════════════

    private Token refreshToken() {
        String body = rawPost(properties.resolvedTokenUrl(),
                new QqModels.TokenRequest(properties.getAppId(), properties.getAppSecret()));
        if (QqText.isBlank(body)) throw new QqException("Empty QQ token response");
        try {
            JsonNode node = QqJson.readTree(body);
            if (node == null) throw new QqException("Empty QQ token response");
            String access = node.path("access_token").asText(null);
            if (QqText.isBlank(access)) {
                int code = errorCode(node);
                String message = node.path("message").asText("QQ token request failed");
                throw new QqException(200, code, message);
            }
            long expires = seconds(node.path("expires_in"));
            return new Token(access,
                    Instant.now().plusSeconds(Math.max(30, expires - TOKEN_MARGIN_SECONDS)));
        } catch (IOException e) {
            throw new QqException("Cannot decode QQ token response", e);
        }
    }

    private String send(String method, String path, Object body) {
        try {
            return sendOnce(method, path, body);
        } catch (QqException e) {
            if (isTokenError(e)) {
                invalidateToken();
                return sendOnce(method, path, body);
            }
            throw e;
        }
    }

    private String sendOnce(String method, String path, Object body) {
        HttpRequest.Builder builder = HttpRequest.newBuilder(uri(path))
                .timeout(REQUEST_TIMEOUT)
                .header("Authorization", "QQBot " + token());
        if (body == null) {
            builder.method(method, HttpRequest.BodyPublishers.noBody());
        } else {
            builder.header("Content-Type", "application/json; charset=utf-8")
                    .method(method, HttpRequest.BodyPublishers.ofString(
                            QqJson.write(body), StandardCharsets.UTF_8));
        }
        try {
            HttpResponse<String> response = http.send(builder.build(),
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            int status = response.statusCode();
            String text = response.body();
            if (status < 200 || status >= 300) throw apiError(status, text);
            if (!QqText.isBlank(text)) {
                JsonNode node = QqJson.readTree(text);
                int code = errorCode(node);
                if (code != 0) throw new QqException(status, code, errorMessage(node));
            }
            return text;
        } catch (IOException e) {
            throw new QqException("QQ request failed: " + method + " " + path, e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new QqException("QQ request interrupted: " + method + " " + path, e);
        }
    }

    private String rawPost(String url, Object body) {
        HttpRequest request = HttpRequest.newBuilder(uri(url))
                .timeout(REQUEST_TIMEOUT)
                .header("Content-Type", "application/json; charset=utf-8")
                .POST(HttpRequest.BodyPublishers.ofString(QqJson.write(body), StandardCharsets.UTF_8))
                .build();
        try {
            HttpResponse<String> response = http.send(request,
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            int status = response.statusCode();
            String text = response.body();
            if (status < 200 || status >= 300) throw apiError(status, text);
            return text;
        } catch (IOException e) {
            throw new QqException("QQ token request failed", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new QqException("QQ token request interrupted", e);
        }
    }

    private URI uri(String path) {
        if (path.startsWith("http://") || path.startsWith("https://")) return URI.create(path);
        String base = properties.resolvedApiUrl();
        return URI.create(base + (path.startsWith("/") ? path : "/" + path));
    }

    // ════ Responses ═══════════════

    private static <T> T parse(String text, Class<T> type) {
        return type == null ? null : QqJson.read(text, type);
    }

    private static QqException apiError(int status, String body) {
        if (QqText.isBlank(body)) return new QqException(status, 0, "QQ API error: " + status);
        try {
            JsonNode node = QqJson.readTree(body);
            return new QqException(status, errorCode(node), errorMessage(node));
        } catch (IOException e) {
            return new QqException(status, 0, "QQ API error: " + status);
        }
    }

    private static int errorCode(JsonNode node) {
        if (node == null) return 0;
        int code = node.path("err_code").asInt(0);
        return code != 0 ? code : node.path("code").asInt(0);
    }

    private static String errorMessage(JsonNode node) {
        if (node == null) return "QQ API error";
        String message = node.path("message").asText("");
        return QqText.isBlank(message) ? "QQ API error" : message;
    }

    private static boolean isTokenError(QqException e) {
        if (e.status() == 401) return true;
        int code = e.code();
        return code == 11243 || code == 11244 || code == 11245;
    }

    private static long seconds(JsonNode node) {
        if (node == null || node.isNull()) return 7200;
        if (node.isTextual()) {
            try {
                return Long.parseLong(node.asText());
            } catch (NumberFormatException e) {
                return 7200;
            }
        }
        long value = node.asLong();
        return value <= 0 ? 7200 : value;
    }

    private record Token(String value, Instant expiresAt) {
    }
}
