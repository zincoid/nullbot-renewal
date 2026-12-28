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
 * 同步 HTTP 服务。普通请求返回响应状态，打开流和下载文件要求 2xx 响应。
 * <p>Synchronous HTTP requests return the status code. Streams and downloads require a 2xx response.</p>
 */
public interface HttpService {

    /**
     * 发送 GET 请求。
     * <p>Sends a GET request.</p>
     *
     * @param url     the request URL
     * @param options the request options
     * @return the response
     * @throws BotException if the request fails or the body exceeds the configured limit
     */
    Response get(String url, Options options);

    /**
     * 发送带字节请求体的 POST 请求。
     * <p>Sends a POST request with a byte body.</p>
     *
     * @param url         the request URL
     * @param body        the request body
     * @param contentType the content type, null or blank for application/octet-stream
     * @param options     the request options
     * @return the response
     * @throws BotException if the request fails or the body exceeds the configured limit
     */
    Response post(String url, byte[] body, String contentType, Options options);

    /**
     * 以 multipart/form-data 上传单个文件字段。
     * <p>Uploads a single file field as multipart/form-data.</p>
     *
     * @param url       the request URL
     * @param fieldName the form field name
     * @param filename  the uploaded filename
     * @param content   the file content
     * @param options   the request options
     * @return the response
     * @throws BotException if the request fails or the body exceeds the configured limit
     */
    Response upload(String url, String fieldName, String filename, byte[] content, Options options);

    /**
     * 打开响应流，调用方负责关闭。
     * <p>Opens the response stream. The caller closes it.</p>
     *
     * @param url the source URL
     * @return the open response body
     * @throws BotException if the request fails or the status is outside 2xx
     */
    InputStream open(String url);

    /**
     * 下载到同目录临时文件，成功后替换目标文件。自动创建缺失的父目录。
     * <p>Creates missing directories and replaces the target only after the download succeeds.</p>
     *
     * @param url    the source URL
     * @param target the destination file
     * @return the target path
     * @throws BotException if the download fails or the status is outside 2xx
     */
    Path download(String url, Path target);

    /**
     * HTTP 响应。
     * <p>An HTTP response.</p>
     *
     * @param status      the HTTP status code
     * @param body        the response body
     * @param contentType the content type header, never null
     */
    record Response(int status, byte[] body, String contentType) {

        /**
         * 创建响应，空值归一化为空数组或空字符串。
         * <p>Creates a response, normalizing nulls to an empty array or string.</p>
         */
        public Response {
            body = body == null ? new byte[0] : body;
            contentType = contentType == null ? "" : contentType;
        }

        /**
         * 是否返回 2xx。
         * <p>Whether the status is 2xx.</p>
         *
         * @return true for a 2xx status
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
     * GET、POST 与文件上传的不可变选项，从 {@link #defaults()} 开始配置。
     * <p>Immutable GET, POST and upload options built from {@link #defaults()}.</p>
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
         * 返回默认选项。
         * <p>Returns the default options.</p>
         *
         * @return the default options
         */
        public static Options defaults() {
            return DEFAULTS;
        }

        /**
         * 返回请求头。
         * <p>Returns the request headers.</p>
         *
         * @return the immutable request headers
         */
        public Map<String, String> headers() {
            return headers;
        }

        /**
         * 返回连接超时。
         * <p>Returns the connect timeout.</p>
         *
         * @return the connect timeout
         */
        public Duration connectTimeout() {
            return connectTimeout;
        }

        /**
         * 返回请求超时。
         * <p>Returns the request timeout.</p>
         *
         * @return the request timeout
         */
        public Duration requestTimeout() {
            return requestTimeout;
        }

        /**
         * 返回重试次数。
         * <p>Returns the retry count.</p>
         *
         * @return the retry count
         */
        public int retries() {
            return retries;
        }

        /**
         * 返回响应体上限。
         * <p>Returns the response body limit.</p>
         *
         * @return the maximum response body bytes
         */
        public int maxBytes() {
            return maxBytes;
        }

        /**
         * 返回代理地址。
         * <p>Returns the proxy address.</p>
         *
         * @return the proxy address, blank when unused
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
         * 返回已解析的代理主机和端口，配置时不查询 DNS。
         * <p>Returns the proxy endpoint without resolving its host via DNS.</p>
         *
         * @return the unresolved address, or null if no proxy is configured
         */
        public InetSocketAddress proxyAddress() {
            return proxy;
        }

        /**
         * 返回添加或替换一个请求头后的选项。
         * <p>Returns options with one header added or replaced.</p>
         *
         * @param name  the header name
         * @param value the header value
         * @return the new options
         */
        public Options withHeader(String name, String value) {
            return withHeaders(Collections.singletonMap(name, value));
        }

        /**
         * 返回合并请求头后的选项。
         * <p>Returns options with the headers merged.</p>
         *
         * @param values the headers to merge
         * @return the new options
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
         * 返回使用指定连接超时的选项。
         * <p>Returns options with the given connect timeout.</p>
         *
         * @param timeout the connect timeout
         * @return the new options
         */
        public Options withConnectTimeout(Duration timeout) {
            return new Options(headers, timeout, requestTimeout, retries, maxBytes, proxy);
        }

        /**
         * 返回使用指定请求超时的选项。
         * <p>Returns options with the given request timeout.</p>
         *
         * @param timeout the request timeout
         * @return the new options
         */
        public Options withRequestTimeout(Duration timeout) {
            return new Options(headers, connectTimeout, timeout, retries, maxBytes, proxy);
        }

        /**
         * 返回使用指定重试次数的选项。
         * <p>Returns options with the given retry count.</p>
         *
         * @param retries the retry count
         * @return the new options
         */
        public Options withRetries(int retries) {
            return new Options(headers, connectTimeout, requestTimeout, retries, maxBytes, proxy);
        }

        /**
         * 返回使用指定响应体上限的选项。
         * <p>Returns options with the given response body limit.</p>
         *
         * @param maxBytes the maximum response body bytes
         * @return the new options
         */
        public Options withMaxBytes(int maxBytes) {
            return new Options(headers, connectTimeout, requestTimeout, retries, maxBytes, proxy);
        }

        /**
         * 设置 HTTP 代理，可使用主机名、IPv4 或 IPv6 地址。空白地址清除代理。
         * <p>Sets an HTTP proxy by hostname, IPv4 or IPv6 address. A blank address clears the proxy.</p>
         *
         * @param proxy the host and port, optionally prefixed with http:// or https://
         * @return the new options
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
