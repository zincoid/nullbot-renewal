package com.zincoid.nullbot.core.platform.http;

import com.zincoid.nullbot.api.exception.BotException;
import com.zincoid.nullbot.api.util.AtomicFiles;
import org.apache.commons.io.IOUtils;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Path;
import java.time.Duration;

/**
 * 使用固定超时打开 HTTP 响应流或将内容下载到文件。
 * <p>Opens HTTP streams and downloads files with fixed timeouts.</p>
 */
final class UrlDownloader {

    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(10);
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(30);

    private static final HttpClient HTTP_CLIENT = HttpSupport.client(null, CONNECT_TIMEOUT, false);

    private UrlDownloader() {
    }

    static Path download(String url, Path target) {
        if (target == null) throw BotException.invalid("Missing target");
        try (InputStream in = open(url)) {
            AtomicFiles.copy(in, target);
            return target;
        } catch (IOException e) {
            throw BotException.external("Download failed", e);
        }
    }

    static InputStream open(String url) {
        URI uri = HttpSupport.uri(url);
        HttpRequest request;
        try {
            request = HttpRequest.newBuilder(uri)
                    .timeout(REQUEST_TIMEOUT)
                    .GET()
                    .build();
        } catch (IllegalArgumentException e) {
            throw BotException.invalid("Invalid HTTP request", e);
        }
        try {
            HttpResponse<InputStream> resp = HTTP_CLIENT.send(
                    request, HttpResponse.BodyHandlers.ofInputStream());
            if (resp.statusCode() / 100 != 2) {
                IOUtils.closeQuietly(resp.body());
                throw BotException.external("Download failed: status=" + resp.statusCode());
            }
            return resp.body();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw BotException.external("Download interrupted", e);
        } catch (IOException e) {
            throw BotException.external("Download failed", e);
        }
    }
}
