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
public class BotNameResolver {

    private static final long USER_TTL_MILLIS = Duration.ofHours(1).toMillis();
    private static final long GROUP_TTL_MILLIS = Duration.ofHours(12).toMillis();
    private static final int MAX_ENTRIES = 2048;

    private final Map<String, Cached> users = lru();
    private final Map<String, Cached> groups = lru();

    /**
     * 优先使用缓存的昵称，平台查询失败时返回原始 ID。
     * <p>Uses the cached nickname when possible and falls back to the id on lookup failure.</p>
     *
     * @param client the outbound client
     * @param userId the platform user id
     * @return the nickname or the supplied id
     */
    public String userName(BotClient client, String userId) {
        return name(users, userId, USER_TTL_MILLIS,
                () -> client.getUserInfo(userId).nickname());
    }

    /**
     * 优先使用缓存的群名，平台查询失败时返回原始 ID。
     * <p>Uses the cached group name when possible and falls back to the id on lookup failure.</p>
     *
     * @param client  the outbound client
     * @param groupId the platform group id
     * @return the group name or the supplied id
     */
    public String groupName(BotClient client, String groupId) {
        return name(groups, groupId, GROUP_TTL_MILLIS,
                () -> client.getGroupInfo(groupId).name());
    }

    private static String name(
            Map<String, Cached> cache, String id, long ttlMillis,
            Supplier<String> query) {
        long now = System.currentTimeMillis();
        Cached cached = cache.get(id);
        if (cached != null) {
            if (cached.expiresAt() > now) return cached.value();
            cache.remove(id, cached);
        }
        try {
            String value = query.get();
            if (value == null || value.isBlank() || value.equals(id)) {
                return id;
            }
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

    private record Cached(String value, long expiresAt) {
    }
}
