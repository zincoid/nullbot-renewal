package com.zincoid.nullbot.core.module.config;

import com.zincoid.nullbot.api.exception.BotException;
import com.zincoid.nullbot.api.model.GroupSettings;
import com.zincoid.nullbot.api.model.UserSettings;
import com.zincoid.nullbot.api.service.GroupSettingOperations;
import com.zincoid.nullbot.api.service.UserSettingOperations;
import com.zincoid.nullbot.core.module.rule.GroupRateLimiter;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
class SettingTransactionTests {

    private final String id = UUID.randomUUID().toString();

    @Autowired
    private GroupSettingOperations groups;
    @Autowired
    private UserSettingOperations users;
    @Autowired
    private TransactionTemplate transactions;
    @Autowired
    private JdbcTemplate database;

    @AfterEach
    void removeCommittedSettings() {
        database.update("DELETE FROM group_setting WHERE group_id = ?", id);
        database.update("DELETE FROM user_setting WHERE user_id = ?", id);
    }

    @Test
    void invalidLimitsCannotCreateGroupSettings() {
        for (int value : List.of(0, -1)) {
            assertInvalid(GroupSettings.builder(id).limitCapacity(value).build());
            assertInvalid(GroupSettings.builder(id).limitRefill(value).build());
            assertInvalid(GroupSettings.builder(id).limitInterval(value).build());
        }
        assertThat(groupCount()).isZero();
    }

    @Test
    void refillIntervalMustFitTheNanosecondClock(@Autowired GroupRateLimiter limiter) {
        int maxMinutes = Math.toIntExact(Duration.ofNanos(Long.MAX_VALUE).toMinutes());
        groups.update(GroupSettings.builder(id).limitInterval(maxMinutes).build());
        assertThat(limiter.tryConsume(id, "user", "Echo")).isTrue();

        assertInvalid(GroupSettings.builder(id).limitInterval(maxMinutes + 1).build());
        assertThat(groups.get(id).limitInterval()).isEqualTo(maxMinutes);
    }

    @Test
    void invalidUpdatesLeaveTheCacheAndStoredSettingsIntact() {
        GroupSettings original = groups.get(id);
        assertInvalid(GroupSettings.builder(id).limitCapacity(0).aiPrompt("new").build());
        for (double value : List.of(-0.1, 1.1, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY)) {
            assertInvalid(GroupSettings.builder(id).aiChatFrequency(value).limitCapacity(12).build());
        }

        assertThat(groups.get(id)).isSameAs(original);
        transactions.executeWithoutResult(_ -> assertThat(groups.get(id)).isEqualTo(original));
    }

    @Test
    void ownerOnlyUpdatesKeepExistingSettingsAndTheirCachedSnapshots() {
        groups.update(GroupSettings.builder(id).aiPrompt("group").build());
        users.update(UserSettings.builder(id).privateAiPrompt("user").build());
        GroupSettings group = groups.get(id);
        UserSettings user = users.get(id);

        groups.update(GroupSettings.builder(id).build());
        users.update(UserSettings.builder(id).build());

        assertThat(groups.get(id)).isSameAs(group);
        assertThat(users.get(id)).isSameAs(user);
    }

    @Test
    void partialUpdatesAcceptProbabilityEndpointsAndPositiveLimits() {
        groups.update(GroupSettings.builder(id)
                .aiChatFrequency(0.0)
                .limitCapacity(Integer.MAX_VALUE)
                .limitRefill(Integer.MAX_VALUE)
                .build());
        assertThat(groups.get(id).aiChatFrequency()).isZero();
        assertThat(groups.get(id).limitRefill()).isEqualTo(Integer.MAX_VALUE);

        groups.update(GroupSettings.builder(id).aiChatFrequency(1.0).limitRefill(1).limitInterval(1).build());

        GroupSettings group = groups.get(id);
        assertThat(group.aiChatFrequency()).isEqualTo(1.0);
        assertThat(group.limitCapacity()).isEqualTo(Integer.MAX_VALUE);
        assertThat(group.limitRefill()).isOne();
        assertThat(group.limitInterval()).isOne();
    }

    @Test
    void rollbackKeepsBothCachedSnapshots() {
        GroupSettings group = groups.get(id);
        UserSettings user = users.get(id);

        transactions.executeWithoutResult(status -> {
            groups.update(GroupSettings.builder(id).limitCapacity(27).build());
            users.update(UserSettings.builder(id).privateAiPrompt("draft").build());
            assertThat(groups.get(id).limitCapacity()).isEqualTo(27);
            assertThat(users.get(id).privateAiPrompt()).isEqualTo("draft");
            status.setRollbackOnly();
        });

        assertThat(groups.get(id)).isEqualTo(group);
        assertThat(users.get(id)).isEqualTo(user);
    }

    @Test
    void rollbackOfFirstReadDoesNotSuppressGroupCreation() {
        transactions.executeWithoutResult(status -> {
            groups.get(id);
            status.setRollbackOnly();
        });

        assertThat(groupCount()).isZero();
        assertThat(groups.get(id).limitCapacity()).isEqualTo(5);
        assertThat(groupCount()).isOne();
    }

    @Test
    void commitRefreshesBothCachedSnapshots() {
        groups.get(id);
        users.get(id);

        transactions.executeWithoutResult(status -> {
            groups.update(GroupSettings.builder(id).limitCapacity(19).build());
            users.update(UserSettings.builder(id).privateAiPrompt("saved").build());
        });

        assertThat(groups.get(id).limitCapacity()).isEqualTo(19);
        assertThat(users.get(id).privateAiPrompt()).isEqualTo("saved");
    }

    private void assertInvalid(GroupSettings changes) {
        assertThatThrownBy(() -> groups.update(changes)).isInstanceOfSatisfying(BotException.class,
                error -> assertThat(error.kind()).isEqualTo(BotException.Kind.INVALID));
    }

    private int groupCount() {
        return database.queryForObject("SELECT COUNT(*) FROM group_setting WHERE group_id = ?", Integer.class, id);
    }
}
