package com.zincoid.nullbot.core.module;

import com.zincoid.nullbot.core.module.common.GroupService;
import com.zincoid.nullbot.core.module.common.UserService;
import com.zincoid.nullbot.core.module.setting.GroupKeywordService;
import com.zincoid.nullbot.core.module.setting.GroupRateLimiter;
import com.zincoid.nullbot.core.module.setting.GroupSettingService;
import com.zincoid.nullbot.core.module.setting.UserSettingService;
import com.zincoid.nullbot.core.module.usage.AiUsageService;
import com.zincoid.nullbot.core.module.usage.CmdUsageService;
import com.zincoid.nullbot.core.platform.exception.BotException;
import com.zincoid.nullbot.core.platform.persistence.enums.AiSource;
import com.zincoid.nullbot.core.platform.persistence.enums.ChatType;
import com.zincoid.nullbot.core.platform.persistence.enums.Effort;
import com.zincoid.nullbot.core.platform.persistence.enums.Language;
import com.zincoid.nullbot.core.platform.persistence.po.GroupSetting;
import com.zincoid.nullbot.core.platform.persistence.po.User;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class ServiceIntegrationTests {

    @Autowired
    private GroupService groups;
    @Autowired
    private GroupKeywordService keywords;
    @Autowired
    private UserService users;
    @Autowired
    private GroupSettingService settings;
    @Autowired
    private GroupRateLimiter limiter;
    @Autowired
    private CmdUsageService usage;
    @Autowired
    private AiUsageService aiUsage;

    @Test
    void registeringAgainPreservesPermissionsAndRefreshesNames() {
        groups.register("g", "First");
        users.register("u", "First");
        assertThat(groups.isCmdEnabled("g")).isTrue();
        assertThat(users.isPrivateCmdEnabled("u")).isFalse();
        groups.updatePermissions("g", groups.getAccess("g"), false, false);
        users.updatePermissions("u", users.getAccess("u"), true, true);

        groups.register("g", "Second");
        users.register("u", "Second");

        assertThat(groups.isCmdEnabled("g")).isFalse();
        assertThat(users.isPrivateCmdEnabled("u")).isTrue();
        assertThat(groups.getById("g").getName()).isEqualTo("Second");
        assertThat(users.getById("u").getName()).isEqualTo("Second");
    }

    @Test
    void sqlitePaginationCountsOnlyMatchingRows() {
        users.register("u1", "match");
        users.register("u2", "match");
        users.register("u3", "match");
        users.register("u4", "unrelated");

        var page = users.page("match", 2, 2);

        assertThat(page.getTotal()).isEqualTo(3);
        assertThat(page.getRecords()).extracting(User::getId).containsExactly("u3");
    }

    @Test
    void onlyGroupDefaultsArePersistedOnFirstRead(
            @Autowired UserSettingService userSettings, @Autowired JdbcTemplate database) {
        String id = "default-settings";
        GroupSetting group = settings.get(id);
        var user = userSettings.get(id);

        assertThat(group.getLanguage()).isEqualTo(Language.AUTO);
        assertThat(group.getAiEffort()).isEqualTo(Effort.HIGH);
        assertThat(user.getPrivateAiEffort()).isEqualTo(Effort.HIGH);
        assertThat(user.getId()).isNull();
        assertThat(database.queryForObject(
                "SELECT id FROM group_setting WHERE group_id = ?", Long.class, id))
                .isEqualTo(group.getId());
        assertThat(database.queryForObject(
                "SELECT COUNT(*) FROM user_setting WHERE user_id = ?", Integer.class, id))
                .isZero();
    }

    @Test
    void changingGroupPolicyReplacesTheRateLimitBucket() {
        String group = "rate-test";
        settings.update(GroupSetting.builder().groupId(group).limitCapacity(1).build());
        assertThat(limiter.tryConsume(group, "u", "Echo")).isTrue();
        assertThat(limiter.tryConsume(group, "u", "Echo")).isFalse();

        settings.update(GroupSetting.builder().groupId(group).limitCapacity(2).build());

        assertThat(limiter.tryConsume(group, "u", "Echo")).isTrue();
    }

    @Test
    void usageAddsToOneDailyRow() {
        LocalDate today = LocalDate.now();
        usage.increase(ChatType.GROUP, "g", "u", "Echo");
        usage.increase(ChatType.GROUP, "g", "u", "Echo");

        assertThat(usage.total("u")).isEqualTo(2);
        assertThat(usage.stats(today, today, 10).total()).isEqualTo(2);
    }

    @Test
    void aiUsageIncludesCompactionAndKeepsTheSourceBreakdown() {
        LocalDate today = LocalDate.now();
        aiUsage.increase(ChatType.GROUP, "g", "u", AiSource.GROUP_CHAT, 12, 5);
        aiUsage.increase(ChatType.GROUP, "g", AiSource.COMPACT, 20, 3);

        var stats = aiUsage.stats(today, today, 10);
        assertThat(aiUsage.total()).isEqualTo(new AiUsageService.Total(2, 32, 8));
        assertThat(stats.triggers()).containsExactlyInAnyOrder(
                new AiUsageService.Rank("group_chat", 1, 12, 5),
                new AiUsageService.Rank("compact", 1, 20, 3));
        assertThat(stats.topGroups()).containsExactly(new AiUsageService.Rank("g", 2, 32, 8));
    }

    @Test
    void keywordChangesStayInTheOwningGroup() {
        var rule = keywords.add("a", "hi", "Echo", List.of("first"));
        Long id = rule.getId();
        keywords.add("b", "hi", "Echo", List.of("second"));

        expectNotFound(() -> keywords.update("b", id, "bye", "Help", null));
        expectNotFound(() -> keywords.setEnabled("b", id, false));
        expectNotFound(() -> keywords.delete("b", id));

        assertThat(keywords.listEnabled("a")).containsExactly(rule);
        keywords.setEnabled("a", id, false);
        assertThat(keywords.listEnabled("a")).isEmpty();
        keywords.update("a", id, "hi", "Help", null);
        var updated = keywords.listAll("a").getFirst();
        assertThat(updated.getCmd()).isEqualTo("Help");
        assertThat(updated.getArgs()).isEmpty();
        assertThat(updated.getEnabled()).isFalse();
        keywords.delete("a", id);
        assertThat(keywords.listAll("a")).isEmpty();
        assertThat(keywords.listAll("b")).hasSize(1);
    }

    private static void expectNotFound(Runnable change) {
        assertThatThrownBy(change::run).isInstanceOfSatisfying(BotException.class,
                error -> assertThat(error.kind()).isEqualTo(BotException.Kind.NOT_FOUND));
    }
}
