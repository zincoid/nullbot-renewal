package com.zincoid.nullbot.core.bot.account;

import com.zincoid.nullbot.spi.port.BotClient;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;

/**
 * 缓存平台返回的昵称和群名，查询失败时回退为 ID。
 * <p>Caches user and group names and falls back to ids on lookup failure.</p>
 */
@Slf4j
@Component
public class BotNames {

    private static final long USER_TTL_MILLIS = Duration.ofHours(1).toMillis();
    private static final long GROUP_TTL_MILLIS = Duration.ofHours(12).toMillis();
    private static final int MAX_ENTRIES = 2048;

    private final Map<String, Cached> users = lru();
    private final Map<String, Cached> groups = lru();

    // ════ Name ════════════════════

    public String userName(BotClient client, String userId) {
        return name(users, userId, USER_TTL_MILLIS,
                () -> client.getUserInfo(userId).nickname());
    }

    public String groupName(BotClient client, String groupId) {
        return name(groups, groupId, GROUP_TTL_MILLIS,
                () -> client.getGroupInfo(groupId).name());
    }

    // ════ Helpers ═════════════════

    private static String name(Map<String, Cached> cache, String id, long ttlMillis,
                               Supplier<String> query) {
        long now = System.currentTimeMillis();
        Cached cached = cache.get(id);
        if (cached != null) {
            if (cached.expiresAt() > now) return cached.value();
            cache.remove(id, cached);
        }
        try {
            String value = query.get();
            if (value == null || value.isBlank() || value.equals(id)) return id;
            cache.put(id, new Cached(value, now + ttlMillis));
            return value;
        } catch (RuntimeException e) {
            log.warn("Failed to query name: {}", id, e);
            return id;
        }
    }

    private static Map<String, Cached> lru() {
        return Collections.synchronizedMap(new LinkedHashMap<>(64, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<String, Cached> eldest) {
                return size() > MAX_ENTRIES;
            }
        });
    }

    // ════ Records ═════════════════

    private record Cached(String value, long expiresAt) {
    }
}
