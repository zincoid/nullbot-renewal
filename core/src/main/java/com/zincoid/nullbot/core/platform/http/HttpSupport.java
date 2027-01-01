package com.zincoid.nullbot.core.platform.http;

import com.zincoid.nullbot.api.exception.BotException;

import java.net.InetSocketAddress;
import java.net.ProxySelector;
import java.net.URI;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 校验 HTTP 地址，按代理、超时和协议版本复用客户端。
 * <p>Validates HTTP URLs and reuses clients by proxy, timeout and protocol version.</p>
 */
final class HttpSupport {

    private static final Map<ClientKey, HttpClient> CLIENTS = new ConcurrentHashMap<>();

    private HttpSupport() {
    }

    /**
     * 解析并校验 HTTP(S) URL。
     * <p>Parses and validates an HTTP(S) URL.</p>
     *
     * @param url the request URL
     * @return the parsed URI
     */
    static URI uri(String url) {
        if (url == null || url.isBlank()) throw BotException.invalid("Missing URL");
        URI uri;
        try {
            uri = URI.create(url);
        } catch (IllegalArgumentException e) {
            throw BotException.invalid("Malformed URL", e);
        }
        String scheme = uri.getScheme();
        if (!"http".equalsIgnoreCase(scheme) && !"https".equalsIgnoreCase(scheme)) {
            throw BotException.invalid("Unsupported URL scheme: " + scheme);
        }
        return uri;
    }

    /**
     * 返回共享的 HTTP 客户端，按代理、连接超时与 HTTP 版本复用。
     * <p>Returns a shared HTTP client, reused by proxy, connect timeout, and HTTP version.</p>
     *
     * @param proxy          the proxy address, or null for no proxy
     * @param connectTimeout the connection timeout
     * @param http11         whether to force HTTP/1.1
     * @return the HTTP client
     */
    static HttpClient client(InetSocketAddress proxy, Duration connectTimeout, boolean http11) {
        ClientKey key = new ClientKey(proxy, connectTimeout, http11);
        return CLIENTS.computeIfAbsent(key, HttpSupport::build);
    }

    private static HttpClient build(ClientKey key) {
        HttpClient.Builder builder = HttpClient.newBuilder()
                .connectTimeout(key.connectTimeout())
                .followRedirects(HttpClient.Redirect.NORMAL);
        if (key.http11()) {
            builder.version(HttpClient.Version.HTTP_1_1);
        }
        if (key.proxy() != null) {
            builder.proxy(ProxySelector.of(key.proxy()));
        }
        return builder.build();
    }

    private record ClientKey(InetSocketAddress proxy, Duration connectTimeout, boolean http11) {
    }
}
