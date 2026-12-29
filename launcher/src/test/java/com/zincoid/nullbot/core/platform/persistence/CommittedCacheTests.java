package com.zincoid.nullbot.core.platform.persistence;

import org.junit.jupiter.api.Test;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

class CommittedCacheTests {

    @Test
    void invalidationDoesNotWaitForAnOlderLoadOrLetItRestoreStaleData() throws Exception {
        var cache = new CommittedCache<String, String>();
        var loading = new CompletableFuture<Void>();
        var result = new CompletableFuture<String>();
        try (var pool = Executors.newFixedThreadPool(2)) {
            var older = pool.submit(() -> cache.get("key", _ -> {
                loading.complete(null);
                return result.join();
            }));
            try {
                loading.get(5, TimeUnit.SECONDS);
                pool.submit(() -> cache.invalidate("key")).get(2, TimeUnit.SECONDS);
                assertThat(cache.get("key", _ -> "new")).isEqualTo("new");
            } finally {
                result.complete("old");
            }
            assertThat(older.get(5, TimeUnit.SECONDS)).isEqualTo("old");
            assertThat(cache.get("key", _ -> "unexpected")).isEqualTo("new");
        }
    }
}
