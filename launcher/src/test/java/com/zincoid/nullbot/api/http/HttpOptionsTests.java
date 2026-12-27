package com.zincoid.nullbot.api.http;

import com.zincoid.nullbot.api.exception.BotException;
import com.zincoid.nullbot.api.http.HttpService.Options;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.Duration;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class HttpOptionsTests {

    @Test
    void changingOptionsPreservesTheDefaultsAndPreviousHeaders() {
        Options defaults = Options.defaults();
        Options first = defaults.withHeader("Accept", "text/plain");
        Options second = first.withHeaders(Map.of("Accept", "image/png", "X-Test", "yes"))
                .withConnectTimeout(Duration.ofSeconds(1))
                .withRequestTimeout(Duration.ofSeconds(2))
                .withMaxBytes(64)
                .withRetries(2);

        assertThat(defaults.headers()).isEmpty();
        assertThat(defaults.connectTimeout()).isEqualTo(Duration.ofSeconds(10));
        assertThat(defaults.requestTimeout()).isEqualTo(Duration.ofSeconds(20));
        assertThat(defaults.maxBytes()).isEqualTo(8 * 1024 * 1024);
        assertThat(defaults.retries()).isZero();
        assertThat(first.headers()).containsOnlyKeys("Accept").containsEntry("Accept", "text/plain");
        assertThat(second.headers()).containsEntry("Accept", "image/png").containsEntry("X-Test", "yes");
        assertThatThrownBy(() -> second.headers().clear()).isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void rejectsInvalidTimeoutsCountsAndHeadersBeforeSending() {
        Options options = Options.defaults();
        assertThatThrownBy(() -> options.withConnectTimeout(Duration.ZERO)).isInstanceOf(BotException.class);
        assertThatThrownBy(() -> options.withRequestTimeout(Duration.ofMillis(-1))).isInstanceOf(BotException.class);
        assertThatThrownBy(() -> options.withRetries(-1)).isInstanceOf(BotException.class);
        assertThatThrownBy(() -> options.withRetries(6)).isInstanceOf(BotException.class);
        assertThatThrownBy(() -> options.withMaxBytes(0)).isInstanceOf(BotException.class);
        assertThatThrownBy(() -> options.withMaxBytes(Integer.MAX_VALUE)).isInstanceOf(BotException.class);
        assertThatThrownBy(() -> options.withHeader(" ", "x")).isInstanceOf(BotException.class);
        assertThatThrownBy(() -> options.withHeaders(Map.of(" ", "x"))).isInstanceOf(BotException.class);
    }

    @Test
    void normalizesProxyAddressesAndAllowsClearingTheProxy() {
        Options options = Options.defaults().withProxy(" http://proxy.example:8080 ");
        assertThat(options.proxy()).isEqualTo("proxy.example:8080");
        assertThat(options.proxyAddress().isUnresolved()).isTrue();
        assertThat(options.proxyAddress().getHostString()).isEqualTo("proxy.example");
        assertThat(options.proxyAddress().getPort()).isEqualTo(8080);
        assertThat(options.withProxy("https://127.0.0.1:443").proxy()).isEqualTo("127.0.0.1:443");
        assertThat(options.withProxy("[::1]:8080").proxy()).isEqualTo("[::1]:8080");
        assertThat(options.withProxy("::1:8080").proxy()).isEqualTo("[::1]:8080");
        assertThat(options.withProxy("  ").proxy()).isEmpty();
        assertThat(options.withProxy(null).proxy()).isEmpty();
        assertThat(options.withProxy(null).proxyAddress()).isNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "host", ":80", "host:", "host:0", "host:65536", "host:port", "[]:80",
            "bad host:80", "host/path:80", "socks://host:80", "[::1:80", "user@host:80"
    })
    void rejectsMalformedProxyAddresses(String proxy) {
        assertThatThrownBy(() -> Options.defaults().withProxy(proxy))
                .isInstanceOfSatisfying(BotException.class,
                        error -> assertThat(error.kind()).isEqualTo(BotException.Kind.INVALID));
    }
}
