package com.zincoid.nullbot.core.module.rule;

import com.zincoid.nullbot.api.model.GroupSettings;
import com.zincoid.nullbot.api.model.LimitScope;
import com.zincoid.nullbot.core.module.config.GroupSettingService;
import io.github.bucket4j.Bucket;
import io.github.bucket4j.TimeMeter;
import org.springframework.beans.factory.annotation.Autowired;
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
public class GroupRateLimiter {

    private static final long SPAM_INTERVAL_NANOS = Duration.ofMillis(500).toNanos();
    private static final long CLEANUP_INTERVAL_NANOS = Duration.ofMinutes(1).toNanos();

    private final GroupSettingService groupSettingService;
    private final TimeMeter clock;
    private final Map<String, GroupBuckets> groups = new ConcurrentHashMap<>();
    private final AtomicLong lastCleanup;

    @Autowired
    public GroupRateLimiter(GroupSettingService groupSettingService) {
        this(groupSettingService, TimeMeter.SYSTEM_NANOTIME);
    }

    GroupRateLimiter(GroupSettingService groupSettingService, TimeMeter clock) {
        this.groupSettingService = groupSettingService;
        this.clock = clock;
        this.lastCleanup = new AtomicLong(clock.currentTimeNanos());
    }

    /**
     * 尝试消费一个功能令牌。
     * <p>Tries to consume one function token.</p>
     *
     * @param groupId  the platform group id
     * @param userId   the operator's platform id
     * @param function the function name, such as a command name or AI chat
     * @return true when rate limiting is disabled for the group or the call is allowed
     */
    public boolean tryConsume(String groupId, String userId, String function) {
        GroupSettings setting = groupSettingService.get(groupId);
        if (!Boolean.TRUE.equals(setting.limitEnabled())) {
            reset(groupId);
            return true;
        }
        cleanup();
        Policy policy = Policy.of(setting);
        String key = policy.key(userId, function);
        AtomicBoolean allowed = new AtomicBoolean();
        groups.compute(groupId, (_, current) -> {
            GroupBuckets group = current != null && current.policy.equals(policy)
                    ? current : new GroupBuckets(policy);
            allowed.set(group.tryConsume(key, clock));
            return group;
        });
        return allowed.get();
    }

    /**
     * 清除该群缓存的令牌桶与防抖时间。
     * <p>Clears the cached buckets and the spam timestamp of the group.</p>
     *
     * @param groupId the platform group id
     */
    public void reset(String groupId) {
        groups.remove(groupId);
    }

    private void cleanup() {
        long now = clock.currentTimeNanos();
        long last = lastCleanup.get();
        if (now - last < CLEANUP_INTERVAL_NANOS || !lastCleanup.compareAndSet(last, now)) return;
        groups.keySet().forEach(id -> groups.computeIfPresent(id,
                (_, group) -> group.evictFullBuckets(now) ? null : group));
    }

    private record Policy(LimitScope scope, int capacity, int refill, int interval) {

        static Policy of(GroupSettings setting) {
            return new Policy(setting.limitScope(), setting.limitCapacity(),
                    setting.limitRefill(), setting.limitInterval());
        }

        String key(String userId, String function) {
            return switch (scope) {
                case GROUP -> "";
                case USER -> userId;
                case FUNC -> function;
            };
        }

        Bucket newBucket(TimeMeter clock) {
            return Bucket.builder()
                    .withCustomTimePrecision(clock)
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
        private Long lastProcess;

        GroupBuckets(Policy policy) {
            this.policy = policy;
        }

        boolean tryConsume(String key, TimeMeter clock) {
            long now = clock.currentTimeNanos();
            if (isSpam(now)) return false;
            lastProcess = now;
            return buckets.computeIfAbsent(key, _ -> policy.newBucket(clock)).tryConsume(1);
        }

        boolean evictFullBuckets(long now) {
            if (isSpam(now)) return false;
            buckets.values().removeIf(bucket -> bucket.getAvailableTokens() >= policy.capacity());
            return buckets.isEmpty();
        }

        private boolean isSpam(long now) {
            return lastProcess != null && now - lastProcess < SPAM_INTERVAL_NANOS;
        }
    }
}
