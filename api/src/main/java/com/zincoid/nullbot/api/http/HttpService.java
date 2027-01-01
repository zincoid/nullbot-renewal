package com.zincoid.nullbot.api.http;

import com.zincoid.nullbot.api.exception.BotException;

import java.io.InputStream;
import java.net.Inet6Address;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 同步 HTTP 服务。普通请求保留状态码，打开流和下载文件要求 2xx 响应。
 * <p>GET, POST and upload return the status code. Streams and downloads require 2xx.</p>
 */
public interface HttpService {

    /**
     * 发送 GET 请求。
     * <p>Sends a GET request.</p>
     *
     * @param url     the HTTP or HTTPS URL
     * @param options the request options, or {@code null} for defaults
     * @return the response, including non-2xx status codes
     * @throws BotException if the request fails or the response body exceeds the byte limit
     */
    Response get(String url, Options options);

    /**
     * 发送带字节请求体的 POST 请求。
     * <p>Sends a POST request with a byte array as its body.</p>
     *
     * @param url         the HTTP or HTTPS URL
     * @param body        the request bytes, or {@code null} for an empty body
     * @param contentType the media type (null or blank selects {@code application/octet-stream})
     * @param options     the request options, or {@code null} for defaults
     * @return the response, including non-2xx status codes
     * @throws BotException if the request fails or the response body exceeds the byte limit
     */
    Response post(String url, byte[] body, String contentType, Options options);

    /**
     * 以 {@code multipart/form-data} 上传单个文件。
     * <p>Uploads one file as {@code multipart/form-data}.</p>
     *
     * @param url       the HTTP or HTTPS URL
     * @param fieldName a nonblank form field name
     * @param filename  the filename sent to the server, defaulting to {@code file} if null or blank
     * @param content   the file bytes, or {@code null} for an empty file
     * @param options   the request options, or {@code null} for defaults
     * @return the response, including non-2xx status codes
     * @throws BotException if the field name is null or blank, the request fails,
     *         or the response body exceeds the byte limit
     */
    Response upload(String url, String fieldName, String filename, byte[] content, Options options);

    /**
     * 打开 2xx 响应的正文流，调用方负责关闭。
     * <p>Opens the body of a 2xx response. The caller must close the stream.</p>
     *
     * @param url the HTTP or HTTPS URL
     * @return the open response stream
     * @throws BotException if the request fails or the status is outside 2xx
     */
    InputStream open(String url);

    /**
     * 创建缺失的父目录，先写入同目录临时文件，下载成功后替换目标文件。
     * <p>Creates missing parent directories and replaces the target after a successful download.</p>
     *
     * @param url    the HTTP or HTTPS URL
     * @param target the destination file
     * @return the supplied target path
     * @throws BotException if the status is outside 2xx or the download or file write fails
     */
    Path download(String url, Path target);

    /**
     * 包含状态码、原始字节和内容类型的 HTTP 响应。
     * <p>An HTTP response with its status, raw body and content type.</p>
     *
     * @param status      the HTTP status code
     * @param body        the response bytes, empty if absent
     * @param contentType the {@code Content-Type} header, empty if absent
     */
    record Response(int status, byte[] body, String contentType) {

        /**
         * 将 {@code null} 响应体和内容类型分别转为空字节数组和空字符串。
         * <p>Normalizes a missing body or content type to an empty value.</p>
         *
         * @param status      the HTTP status code
         * @param body        the response bytes, or {@code null} for an empty array
         * @param contentType the media type, or {@code null} for an empty string
         */
        public Response {
            body = body == null ? new byte[0] : body;
            contentType = contentType == null ? "" : contentType;
        }

        /**
         * 检查请求是否成功。
         * <p>Checks the HTTP status for success.</p>
         *
         * @return true for status codes 200 through 299
         */
        public boolean ok() {
            return status / 100 == 2;
        }

        /**
         * 以 UTF-8 解码响应体。
         * <p>Decodes the body as UTF-8.</p>
         *
         * @return the decoded text
         */
        public String text() {
            return new String(body, StandardCharsets.UTF_8);
        }
    }

    /**
     * GET、POST 和上传请求的不可变选项。用 {@link #defaults()} 获取初始值。
     * <p>Immutable options for GET, POST and upload requests. Start with {@link #defaults()}.</p>
     */
    final class Options {

        private static final Duration DEFAULT_CONNECT_TIMEOUT = Duration.ofSeconds(10);
        private static final Duration DEFAULT_REQUEST_TIMEOUT = Duration.ofSeconds(20);
        private static final int DEFAULT_MAX_BYTES = 8 * 1024 * 1024;
        private static final int MAX_RETRIES = 5;

        private static final Options DEFAULTS = new Options(
                Map.of(),
                DEFAULT_CONNECT_TIMEOUT,
                DEFAULT_REQUEST_TIMEOUT,
                0,
                DEFAULT_MAX_BYTES,
                null
        );

        private final Map<String, String> headers;
        private final Duration connectTimeout;
        private final Duration requestTimeout;
        private final int retries;
        private final int maxBytes;
        private final InetSocketAddress proxy;

        private Options(Map<String, String> headers, Duration connectTimeout,
                Duration requestTimeout, int retries, int maxBytes, InetSocketAddress proxy) {
            this.headers = Map.copyOf(headers);
            this.connectTimeout = positive(connectTimeout, "connect timeout");
            this.requestTimeout = positive(requestTimeout, "request timeout");
            if (retries < 0 || retries > MAX_RETRIES) {
                throw BotException.invalid("Retries must be 0-" + MAX_RETRIES + ": " + retries);
            }
            if (maxBytes < 1 || maxBytes == Integer.MAX_VALUE) {
                throw BotException.invalid("Invalid max bytes: " + maxBytes);
            }
            this.retries = retries;
            this.maxBytes = maxBytes;
            this.proxy = proxy;
        }

        /**
         * 默认连接超时 10 秒，请求超时 20 秒，响应体上限 8 MiB，不重试。
         * <p>Uses 10 s to connect, 20 s per request, an 8 MiB response limit and no retries.</p>
         *
         * @return the shared defaults with no custom headers or explicit proxy
         */
        public static Options defaults() {
            return DEFAULTS;
        }

        /**
         * 返回自定义请求头。
         * <p>Returns the configured request headers.</p>
         *
         * @return an immutable map, empty by default
         */
        public Map<String, String> headers() {
            return headers;
        }

        /**
         * 返回建立连接的超时时间。
         * <p>Returns the timeout for establishing a connection.</p>
         *
         * @return the connection timeout, 10 seconds by default
         */
        public Duration connectTimeout() {
            return connectTimeout;
        }

        /**
         * 返回单次请求的超时时间。
         * <p>Returns the timeout for each request attempt.</p>
         *
         * @return the request timeout, 20 seconds by default
         */
        public Duration requestTimeout() {
            return requestTimeout;
        }

        /**
         * 返回 I/O 失败后的最大重试次数，不含首次请求。
         * <p>Returns the retry limit after I/O failures, excluding the initial attempt.</p>
         *
         * @return the retry count from 0 to 5, defaulting to 0
         */
        public int retries() {
            return retries;
        }

        /**
         * 返回响应体的字节上限。
         * <p>Returns the response body limit in bytes.</p>
         *
         * @return the maximum byte count, 8 MiB by default
         */
        public int maxBytes() {
            return maxBytes;
        }

        /**
         * 返回代理地址，IPv6 主机用方括号包裹。
         * <p>Formats the proxy address with brackets around IPv6 hosts.</p>
         *
         * @return the proxy as {@code host:port}, or an empty string if no proxy is configured
         */
        public String proxy() {
            if (proxy == null) return "";
            String host = proxy.getHostString();
            if (host.indexOf(':') >= 0) {
                host = "[" + host + "]";
            }
            return host + ":" + proxy.getPort();
        }

        /**
         * 返回代理主机和端口，配置时不查询 DNS。
         * <p>Returns the proxy endpoint without a DNS lookup.</p>
         *
         * @return the unresolved address, or {@code null} if no proxy is configured
         */
        public InetSocketAddress proxyAddress() {
            return proxy;
        }

        /**
         * 添加请求头，已有同名项时替换其值。
         * <p>Adds or replaces a request header.</p>
         *
         * @param name  a nonblank header name
         * @param value a non-null header value
         * @return a new set of options with this header
         * @throws BotException if the name is missing or blank, or the value is null
         */
        public Options withHeader(String name, String value) {
            return withHeaders(Collections.singletonMap(name, value));
        }

        /**
         * 合并请求头，覆盖同名项。
         * <p>Merges headers, replacing entries with the same name.</p>
         *
         * @param values the headers to merge, or {@code null} for no changes
         * @return the merged options, or this instance if the map is null or empty
         * @throws BotException if a name is missing or blank, or a value is null
         */
        public Options withHeaders(Map<String, String> values) {
            if (values == null || values.isEmpty()) return this;
            Map<String, String> copy = new LinkedHashMap<>(headers);
            values.forEach((name, value) -> {
                if (name == null || name.isBlank()) throw BotException.invalid("Blank header name");
                if (value == null) throw BotException.invalid("Null header value: " + name);
                copy.put(name, value);
            });
            return new Options(copy, connectTimeout, requestTimeout, retries, maxBytes, proxy);
        }

        /**
         * 设置连接超时。
         * <p>Sets the connection timeout.</p>
         *
         * @param timeout the connection timeout, which must be positive
         * @return a new set of options with this timeout
         * @throws BotException if the timeout is null, zero or negative
         */
        public Options withConnectTimeout(Duration timeout) {
            return new Options(headers, timeout, requestTimeout, retries, maxBytes, proxy);
        }

        /**
         * 设置单次请求超时。
         * <p>Sets the per-request timeout.</p>
         *
         * @param timeout the request timeout, which must be positive
         * @return a new set of options with this timeout
         * @throws BotException if the timeout is null, zero or negative
         */
        public Options withRequestTimeout(Duration timeout) {
            return new Options(headers, connectTimeout, timeout, retries, maxBytes, proxy);
        }

        /**
         * 设置 I/O 失败后的重试次数。HTTP 状态码本身不会触发重试。
         * <p>Sets the I/O retry limit. HTTP status codes alone do not trigger retries.</p>
         *
         * @param retries the number of additional attempts, from 0 to 5 (default 0)
         * @return a new set of options with this retry limit
         * @throws BotException if the count is outside 0–5
         */
        public Options withRetries(int retries) {
            return new Options(headers, connectTimeout, requestTimeout, retries, maxBytes, proxy);
        }

        /**
         * 限制响应体大小，超限时请求失败。
         * <p>Sets the response body limit in bytes. Oversized responses fail the request.</p>
         *
         * @param maxBytes a positive byte limit below {@link Integer#MAX_VALUE}
         * @return a new set of options with this byte limit
         * @throws BotException if the limit is not positive or equals {@link Integer#MAX_VALUE}
         */
        public Options withMaxBytes(int maxBytes) {
            return new Options(headers, connectTimeout, requestTimeout, retries, maxBytes, proxy);
        }

        /**
         * 设置 HTTP 代理，支持主机名、IPv4 和 IPv6。空值或空白字符串清除代理。
         * <p>Sets a proxy by hostname, IPv4 or IPv6. Null or blank input clears the proxy.</p>
         *
         * @param proxy the proxy as {@code host:port}, optionally prefixed by {@code http://} or {@code https://}
         * @return a new set of options with the proxy set or cleared
         * @throws BotException if the host is invalid or the port is missing or outside 1–65535
         */
        public Options withProxy(String proxy) {
            return new Options(headers, connectTimeout, requestTimeout, retries, maxBytes, parseProxy(proxy));
        }

        private static Duration positive(Duration value, String name) {
            if (value == null || value.isZero() || value.isNegative()) {
                throw BotException.invalid("Invalid " + name + ": " + value);
            }
            return value;
        }

        private static InetSocketAddress parseProxy(String raw) {
            if (raw == null || raw.isBlank()) return null;
            String value = raw.trim().replaceFirst("(?i)^https?://", "");
            int split = value.lastIndexOf(':');
            if (split <= 0) throw BotException.invalid("Missing proxy host or port");
            String host = value.substring(0, split);
            try {
                if (host.indexOf(':') >= 0) {
                    if (host.startsWith("[") && host.endsWith("]")) {
                        host = host.substring(1, host.length() - 1);
                    }
                    Inet6Address.ofLiteral(host);
                } else if (!host.matches("[\\p{L}\\p{N}._-]+")) {
                    throw BotException.invalid("Invalid proxy host");
                }
                int port = Integer.parseInt(value.substring(split + 1));
                if (port < 1 || port > 65535) throw BotException.invalid("Invalid proxy port");
                return InetSocketAddress.createUnresolved(host, port);
            } catch (IllegalArgumentException e) {
                throw BotException.invalid("Invalid proxy address", e);
            }
        }
    }
}
