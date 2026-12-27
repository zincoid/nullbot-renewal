package com.zincoid.nullbot.core.module.config;

import com.zincoid.nullbot.api.model.GroupSettings;
import com.zincoid.nullbot.api.model.UserSettings;
import com.zincoid.nullbot.api.service.GroupSettingOperations;
import com.zincoid.nullbot.api.service.UserSettingOperations;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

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

    private int groupCount() {
        return database.queryForObject("SELECT COUNT(*) FROM group_setting WHERE group_id = ?", Integer.class, id);
    }
}
