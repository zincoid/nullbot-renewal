package com.zincoid.nullbot.core.platform.http;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import com.zincoid.nullbot.api.exception.BotException;
import com.zincoid.nullbot.api.http.HttpService.Options;
import com.zincoid.nullbot.api.http.HttpService.Response;
import com.zincoid.nullbot.api.http.HttpService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.net.http.HttpTimeoutException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@Timeout(10)
class JdkHttpServiceTests {

    private final HttpService http = new JdkHttpService();
    private HttpServer server;
    private String url;

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.start();
        url = "http://127.0.0.1:" + server.getAddress().getPort() + "/";
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    @Test
    void getSendsHeadersAndDecodesUtf8() {
        server.createContext("/", exchange -> {
            exchange.getResponseHeaders().set("Content-Type", "text/plain; charset=utf-8");
            String header = exchange.getRequestHeaders().getFirst("X-Test");
            respond(exchange, 200, exchange.getRequestMethod() + " " + header + " 你好");
        });

        Response response = http.get(url, Options.defaults().withHeader("X-Test", "value"));

        assertThat(response.ok()).isTrue();
        assertThat(response.contentType()).isEqualTo("text/plain; charset=utf-8");
        assertThat(response.text()).isEqualTo("GET value 你好");
    }

    @Test
    void postPreservesBodyAndDefaultsTheContentType() {
        server.createContext("/", exchange -> {
            String type = exchange.getRequestHeaders().getFirst("Content-Type");
            String body = new String(exchange.getRequestBody().readAllBytes(), UTF_8);
            respond(exchange, 201, exchange.getRequestMethod() + " " + type + " " + body);
        });

        Response response = http.post(url, "内容".getBytes(UTF_8), "text/plain", null);

        assertThat(response.status()).isEqualTo(201);
        assertThat(response.text()).isEqualTo("POST text/plain 内容");
        assertThat(http.post(url, null, null, null).text()).isEqualTo("POST application/octet-stream ");
    }

    @Test
    void uploadSendsOneMultipartFileWithTheDeclaredBoundary() {
        server.createContext("/", exchange -> {
            String type = exchange.getRequestHeaders().getFirst("Content-Type");
            exchange.getResponseHeaders().set("Content-Type", type);
            respond(exchange, 200, new String(exchange.getRequestBody().readAllBytes(), UTF_8));
        });

        Response response = http.upload(url, "image", "a.png", "data".getBytes(UTF_8), null);

        String prefix = "multipart/form-data; boundary=";
        assertThat(response.contentType()).startsWith(prefix);
        String boundary = response.contentType().substring(prefix.length());
        assertThat(response.text()).isEqualTo("--" + boundary + "\r\n"
                + "Content-Disposition: form-data; name=\"image\"; filename=\"a.png\"\r\n"
                + "Content-Type: application/octet-stream\r\n\r\ndata\r\n--" + boundary + "--\r\n");
    }

    @Test
    void invalidRequestsFailBeforeConnecting() {
        assertThatThrownBy(() -> http.get("file:///local", null))
                .isInstanceOfSatisfying(BotException.class,
                        error -> assertThat(error.kind()).isEqualTo(BotException.Kind.INVALID));
        assertThatThrownBy(() -> http.open("http://bad host"))
                .isInstanceOf(BotException.class).hasMessageContaining("Malformed URL");
        assertThatThrownBy(() -> http.download(url, null))
                .isInstanceOf(BotException.class).hasMessageContaining("Missing target");
        assertThatThrownBy(() -> http.upload(url, " ", "file", null, null))
                .isInstanceOf(BotException.class).hasMessageContaining("Blank multipart field");
    }

    @Test
    void requestsReturnErrorResponsesWithoutRetryingButStreamsRejectThem() {
        AtomicInteger attempts = new AtomicInteger();
        server.createContext("/", exchange -> {
            attempts.incrementAndGet();
            respond(exchange, 503, "unavailable");
        });

        Response response = http.get(url, Options.defaults().withRetries(2));

        assertThat(response.ok()).isFalse();
        assertThat(response.status()).isEqualTo(503);
        assertThat(response.text()).isEqualTo("unavailable");
        assertThat(attempts.get()).isOne();
        assertThatThrownBy(() -> http.open(url))
                .isInstanceOf(BotException.class).hasMessageContaining("503");
    }

    @Test
    void enforcesLimitForFixedLengthAndChunkedBodies() {
        server.createContext("/fixed", exchange -> respond(exchange, 200, "1234"));
        server.createContext("/chunked", exchange -> {
            try (exchange) {
                exchange.sendResponseHeaders(200, 0);
                exchange.getResponseBody().write("12345".getBytes(UTF_8));
            }
        });
        Options options = Options.defaults().withMaxBytes(4);

        assertThat(http.get(url + "fixed", options).text()).isEqualTo("1234");
        assertThatThrownBy(() -> http.get(url + "fixed", options.withMaxBytes(3)))
                .isInstanceOf(BotException.class).hasMessageContaining("too large");
        assertThatThrownBy(() -> http.get(url + "chunked", options))
                .isInstanceOf(BotException.class).hasMessageContaining("too large");
    }

    @Test
    void timeoutStopsAfterTheConfiguredNumberOfRetries() {
        AtomicInteger attempts = new AtomicInteger();
        // Withhold response headers so each attempt times out
        server.createContext("/", exchange -> attempts.incrementAndGet());
        Options options = Options.defaults().withRequestTimeout(Duration.ofMillis(500)).withRetries(1);

        assertThatThrownBy(() -> http.post(url, null, null, options))
                .isInstanceOfSatisfying(BotException.class,
                        error -> assertThat(error.kind()).isEqualTo(BotException.Kind.EXTERNAL))
                .hasCauseInstanceOf(HttpTimeoutException.class);
        assertThat(attempts.get()).isEqualTo(2);
    }

    @Test
    void resendsThePostBodyAfterAnInterruptedResponse() {
        AtomicInteger attempts = new AtomicInteger();
        server.createContext("/", exchange -> {
            String body = new String(exchange.getRequestBody().readAllBytes(), UTF_8);
            if (attempts.incrementAndGet() == 1) {
                truncate(exchange);
            } else {
                respond(exchange, 200, body);
            }
        });

        Response response = http.post(url, "content".getBytes(UTF_8), null, Options.defaults().withRetries(1));

        assertThat(response.text()).isEqualTo("content");
        assertThat(attempts.get()).isEqualTo(2);
    }

    @Test
    void clientReuseDependsOnProxyConnectTimeoutAndProtocol() {
        Options options = Options.defaults().withProxy("http://proxy.example:8080");
        Options equivalent = options.withProxy("proxy.example:8080");
        Duration timeout = options.connectTimeout();
        var client = HttpSupport.client(options.proxyAddress(), timeout, true);

        assertThat(HttpSupport.client(equivalent.proxyAddress(), timeout, true)).isSameAs(client);
        assertThat(HttpSupport.client(null, timeout, true)).isNotSameAs(client);
        assertThat(HttpSupport.client(options.proxyAddress(), timeout.plusSeconds(1), true)).isNotSameAs(client);
        assertThat(HttpSupport.client(options.proxyAddress(), timeout, false)).isNotSameAs(client);
    }

    @Test
    void usesTheConfiguredProxyForTheRequest() {
        server.createContext("/", exchange -> respond(exchange, 200, exchange.getRequestURI().toString()));
        Options options = Options.defaults().withProxy("127.0.0.1:" + server.getAddress().getPort());
        String target = "http://127.0.0.1:1/forward";

        assertThat(http.get(target, options).text()).isEqualTo(target);
    }

    @Test
    void openLeavesTheResponseStreamForTheCaller() throws IOException {
        server.createContext("/", exchange -> respond(exchange, 200, "stream"));
        try (InputStream input = http.open(url)) {
            assertThat(input.readAllBytes()).isEqualTo("stream".getBytes(UTF_8));
        }
    }

    @Test
    void downloadCreatesParentsAndReplacesExistingFiles(@TempDir Path dir) throws IOException {
        server.createContext("/", exchange -> respond(exchange, 200, "updated"));
        Path target = dir.resolve("nested/file");

        assertThat(http.download(url, target)).isEqualTo(target).hasContent("updated");
        Files.writeString(target, "original");
        assertThat(http.download(url, target)).hasContent("updated");
        try (var files = Files.list(target.getParent())) {
            assertThat(files).containsExactly(target);
        }
    }

    @Test
    void failedDownloadsKeepTheOriginalAndRemoveTemporaryFiles(@TempDir Path dir) throws IOException {
        server.createContext("/missing", exchange -> respond(exchange, 404, "not found"));
        server.createContext("/broken", JdkHttpServiceTests::truncate);
        Path target = Files.writeString(dir.resolve("file"), "original");

        assertThatThrownBy(() -> http.download(url + "missing", target))
                .isInstanceOf(BotException.class).hasMessageContaining("404");
        assertThat(target).hasContent("original");
        assertThatThrownBy(() -> http.download(url + "broken", target))
                .isInstanceOf(BotException.class).hasCauseInstanceOf(IOException.class);
        assertThat(target).hasContent("original");
        try (var files = Files.list(dir)) {
            assertThat(files).containsExactly(target);
        }
    }

    private static void respond(HttpExchange exchange, int status, String text) throws IOException {
        byte[] bytes = text.getBytes(UTF_8);
        try (exchange) {
            exchange.sendResponseHeaders(status, bytes.length);
            exchange.getResponseBody().write(bytes);
        }
    }

    private static void truncate(HttpExchange exchange) throws IOException {
        // Advertise extra bytes to simulate a truncated download
        try (exchange) {
            exchange.getResponseHeaders().set("Connection", "close");
            exchange.sendResponseHeaders(200, 10);
            exchange.getResponseBody().write("part".getBytes(UTF_8));
            exchange.getResponseBody().flush();
        }
    }
}
