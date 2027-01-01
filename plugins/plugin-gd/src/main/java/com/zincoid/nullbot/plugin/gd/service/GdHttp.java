package com.zincoid.nullbot.plugin.gd.service;

import com.zincoid.nullbot.api.exception.BotException;
import com.zincoid.nullbot.api.http.HttpService;
import com.zincoid.nullbot.plugin.gd.config.GdConfig;
import com.zincoid.nullbot.plugin.gd.exception.GdException;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;

/**
 * GD 插件 HTTP 适配器：绑定 GD 配置与宿主 HTTP 服务。
 * <p>HTTP adapter for the GD plugin binding GD configuration to the host HTTP service.</p>
 */
public final class GdHttp {

    private final HttpService http;
    private final HttpService.Options base;

    /**
     * 创建 HTTP 适配器。
     * <p>Creates the HTTP adapter.</p>
     *
     * @param http   the host HTTP service
     * @param config the plugin configuration
     */
    public GdHttp(HttpService http, GdConfig config) {
        this.http = http;
        HttpService.Options options = HttpService.Options.defaults()
                .withConnectTimeout(config.connectTimeout())
                .withRequestTimeout(config.requestTimeout())
                .withRetries(config.retries())
                .withHeader("User-Agent", config.userAgent());
        try {
            options = options.withProxy(config.proxy());
        } catch (BotException e) {
            throw new GdException("Invalid proxy", e);
        }
        this.base = options;
    }

    /**
     * 发送 GET 请求。
     * <p>Sends a GET request.</p>
     *
     * @param url      the request URL
     * @param accept   the accept header, nullable
     * @param maxBytes the maximum accepted body size
     * @return the response
     */
    HttpService.Response get(String url, String accept, int maxBytes) {
        HttpService.Options options = base.withMaxBytes(maxBytes);
        if (accept != null && !accept.isBlank()) {
            options = options.withHeader("Accept", accept);
        }
        try {
            return http.get(url, options);
        } catch (BotException e) {
            throw new GdException("HTTP request failed", e);
        }
    }

    /**
     * 发送表单时省略 User-Agent，避免请求被几何冲刺服务器拒绝。
     * <p>Omits the User-Agent header on form posts because the Geometry Dash server rejects it.</p>
     *
     * @param url      the request URL
     * @param form     the form fields
     * @param maxBytes the maximum response body size in bytes
     * @return the HTTP response
     */
    HttpService.Response postForm(String url, Map<String, String> form, int maxBytes) {
        StringBuilder body = new StringBuilder();
        for (Map.Entry<String, String> entry : form.entrySet()) {
            if (!body.isEmpty()) {
                body.append('&');
            }
            body.append(URLEncoder.encode(entry.getKey(), StandardCharsets.UTF_8))
                    .append('=')
                    .append(URLEncoder.encode(entry.getValue(), StandardCharsets.UTF_8));
        }
        HttpService.Options options = HttpService.Options.defaults()
                .withConnectTimeout(base.connectTimeout())
                .withRequestTimeout(base.requestTimeout())
                .withRetries(base.retries())
                .withMaxBytes(maxBytes)
                .withHeader("User-Agent", "")
                .withProxy(base.proxy());
        try {
            return http.post(url, body.toString().getBytes(StandardCharsets.UTF_8),
                    "application/x-www-form-urlencoded", options);
        } catch (BotException e) {
            throw new GdException("HTTP request failed", e);
        }
    }
}
