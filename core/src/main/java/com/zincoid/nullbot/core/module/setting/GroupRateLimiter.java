package com.zincoid.nullbot.core.module.setting;

import com.zincoid.nullbot.core.platform.persistence.enums.LimitScope;
import com.zincoid.nullbot.core.platform.persistence.po.GroupSetting;
import io.github.bucket4j.Bucket;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 群限速器：按群设置对功能消费做令牌桶限速。
 * <p>Group rate limiter: token-bucket limiting driven by group settings.</p>
 */
@Component
@RequiredArgsConstructor
public class GroupRateLimiter {

    private static final long SPAM_INTERVAL_NANOS = Duration.ofMillis(500).toNanos();
    private static final long CLEANUP_INTERVAL_NANOS = Duration.ofMinutes(1).toNanos();

    private final GroupSettingService groupSettingService;
    private final ConcurrentHashMap<String, GroupBuckets> groups = new ConcurrentHashMap<>();
    private final AtomicLong lastCleanup = new AtomicLong(System.nanoTime());

    // ════ Consume ═════════════════

    /**
     * 尝试消费一个功能令牌。
     * <p>Tries to consume one function token.</p>
     *
     * @param groupId  group platform id
     * @param userId   operator platform user id
     * @param function function name, such as a command name or AI chat
     * @return true when rate limiting is disabled for the group or the call is allowed
     */
    public boolean tryConsume(String groupId, String userId, String function) {
        GroupSetting setting = groupSettingService.get(groupId);
        if (!Boolean.TRUE.equals(setting.getLimitEnabled())) {
            reset(groupId);
            return true;
        }

        cleanup();
        Policy policy = new Policy(setting.getLimitScope(), setting.getLimitCapacity(),
                setting.getLimitRefill(), setting.getLimitInterval());
        AtomicBoolean allowed = new AtomicBoolean();
        groups.compute(groupId, (_, current) -> {
            GroupBuckets group = current != null && current.policy.equals(policy)
                    ? current : new GroupBuckets(policy);
            allowed.set(group.tryConsume(userId, function));
            return group;
        });
        return allowed.get();
    }

    /**
     * 清除该群缓存的令牌桶与防抖时间。
     * <p>Clears the cached buckets and the spam timestamp of the group.</p>
     *
     * @param groupId group platform id
     */
    public void reset(String groupId) {
        groups.remove(groupId);
    }

    private void cleanup() {
        long now = System.nanoTime();
        long last = lastCleanup.get();
        if (now - last < CLEANUP_INTERVAL_NANOS || !lastCleanup.compareAndSet(last, now)) return;
        groups.keySet().forEach(id -> groups.computeIfPresent(id,
                (_, group) -> group.evictFullBuckets(now) ? null : group));
    }

    private record Policy(LimitScope scope, int capacity, int refill, int interval) {

        Bucket newBucket() {
            return Bucket.builder()
                    .addLimit(limit -> limit.capacity(capacity)
                            .refillGreedy(refill, Duration.ofMinutes(interval)))
                    .build();
        }
    }

    /**
     * 同一群内的消费与清理均在按群 ID 执行的 compute 中串行完成。
     * <p>Per-group map operations serialize consumption and eviction for the same group.</p>
     */
    private static final class GroupBuckets {

        private final Policy policy;
        private final Map<String, Bucket> buckets = new HashMap<>();
        private long lastProcess;

        GroupBuckets(Policy policy) {
            this.policy = policy;
        }

        boolean tryConsume(String userId, String function) {
            long now = System.nanoTime();
            if (!buckets.isEmpty() && now - lastProcess < SPAM_INTERVAL_NANOS) return false;
            lastProcess = now;
            String key = switch (policy.scope()) {
                case GROUP -> "";
                case USER -> userId;
                case FUNC -> function;
            };
            return buckets.computeIfAbsent(key, _ -> policy.newBucket()).tryConsume(1);
        }

        boolean evictFullBuckets(long now) {
            if (now - lastProcess < SPAM_INTERVAL_NANOS) return false;
            buckets.values().removeIf(bucket -> bucket.getAvailableTokens() >= policy.capacity());
            return buckets.isEmpty();
        }
    }
}
