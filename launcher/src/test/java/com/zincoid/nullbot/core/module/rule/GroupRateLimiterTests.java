package com.zincoid.nullbot.core.module.rule;

import com.zincoid.nullbot.api.model.GroupSettings;
import com.zincoid.nullbot.api.model.LimitScope;
import com.zincoid.nullbot.core.module.config.GroupSettingService;
import io.github.bucket4j.TimeMeter;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class GroupRateLimiterTests {

    private final GroupSettingService settings = mock(GroupSettingService.class);
    private final TimeMeter clock = mock(TimeMeter.class);

    @Test
    void spamIntervalIsSharedByAllUsersAndFunctionsOfOneGroup() {
        when(settings.get("g")).thenReturn(policy(LimitScope.USER));
        GroupRateLimiter limiter = new GroupRateLimiter(settings, clock);

        assertThat(limiter.tryConsume("g", "u1", "Echo")).isTrue();
        advanceTo(499);
        assertThat(limiter.tryConsume("g", "u2", "Help")).isFalse();
        advanceTo(500);
        assertThat(limiter.tryConsume("g", "u2", "Help")).isTrue();
        advanceTo(1000);
        assertThat(limiter.tryConsume("g", "u1", "Help")).isFalse();
    }

    @Test
    void functionBucketsShareCapacityAcrossUsersAndRefillAfterOneMinute() {
        when(settings.get("g")).thenReturn(policy(LimitScope.FUNC));
        GroupRateLimiter limiter = new GroupRateLimiter(settings, clock);

        assertThat(limiter.tryConsume("g", "u1", "Echo")).isTrue();
        advanceTo(500);
        assertThat(limiter.tryConsume("g", "u2", "Echo")).isFalse();
        advanceTo(1000);
        assertThat(limiter.tryConsume("g", "u2", "Help")).isTrue();
        advanceTo(59_500);
        assertThat(limiter.tryConsume("g", "u1", "Echo")).isFalse();
        advanceTo(60_000);
        assertThat(limiter.tryConsume("g", "u1", "Echo")).isTrue();
        advanceTo(60_500);
        assertThat(limiter.tryConsume("g", "u2", "Help")).isFalse();
    }

    @Test
    void twoTokensPerMinuteRefillContinuously() {
        when(settings.get("g")).thenReturn(GroupSettings.builder("g")
                .limitEnabled(true)
                .limitScope(LimitScope.GROUP)
                .limitCapacity(1)
                .limitRefill(2)
                .limitInterval(1)
                .build());
        GroupRateLimiter limiter = new GroupRateLimiter(settings, clock);

        assertThat(limiter.tryConsume("g", "u", "Echo")).isTrue();
        advanceTo(29_500);
        assertThat(limiter.tryConsume("g", "u", "Echo")).isFalse();
        advanceTo(30_000);
        assertThat(limiter.tryConsume("g", "u", "Echo")).isTrue();
    }

    @Test
    void disablingTheGroupPolicyClearsItsConsumedTokens() {
        var enabled = policy(LimitScope.GROUP);
        var disabled = GroupSettings.builder("g").limitEnabled(false).build();
        when(settings.get("g")).thenReturn(enabled, enabled, disabled, enabled);
        GroupRateLimiter limiter = new GroupRateLimiter(settings, clock);

        assertThat(limiter.tryConsume("g", "u1", "Echo")).isTrue();
        advanceTo(500);
        assertThat(limiter.tryConsume("g", "u2", "Help")).isFalse();
        assertThat(limiter.tryConsume("g", "u2", "Help")).isTrue();
        assertThat(limiter.tryConsume("g", "u1", "Echo")).isTrue();
    }

    private void advanceTo(long millis) {
        when(clock.currentTimeNanos()).thenReturn(Duration.ofMillis(millis).toNanos());
    }

    private static GroupSettings policy(LimitScope scope) {
        return GroupSettings.builder("g")
                .limitEnabled(true)
                .limitScope(scope)
                .limitCapacity(1)
                .limitRefill(1)
                .limitInterval(1)
                .build();
    }
}
