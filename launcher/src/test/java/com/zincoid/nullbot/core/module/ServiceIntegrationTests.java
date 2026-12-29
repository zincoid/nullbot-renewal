package com.zincoid.nullbot.core.module;

import com.zincoid.nullbot.api.exception.BotException;
import com.zincoid.nullbot.api.model.Access;
import com.zincoid.nullbot.api.model.Effort;
import com.zincoid.nullbot.api.model.GroupSettings;
import com.zincoid.nullbot.api.model.GroupView;
import com.zincoid.nullbot.api.model.Language;
import com.zincoid.nullbot.api.model.LimitScope;
import com.zincoid.nullbot.api.model.UserSettings;
import com.zincoid.nullbot.api.model.UserView;
import com.zincoid.nullbot.api.service.GroupOperations;
import com.zincoid.nullbot.api.service.GroupSettingOperations;
import com.zincoid.nullbot.api.service.LanguageResolver;
import com.zincoid.nullbot.api.service.UserOperations;
import com.zincoid.nullbot.api.service.UserSettingOperations;
import com.zincoid.nullbot.core.module.config.ConfigInitializer;
import com.zincoid.nullbot.core.module.config.ConfigKey;
import com.zincoid.nullbot.core.module.config.ConfigService;
import com.zincoid.nullbot.core.module.rule.CmdDisableService;
import com.zincoid.nullbot.core.module.rule.GroupKeywordService;
import com.zincoid.nullbot.core.module.rule.GroupRateLimiter;
import com.zincoid.nullbot.core.module.usage.AiUsageService;
import com.zincoid.nullbot.core.module.usage.CmdUsageService;
import com.zincoid.nullbot.core.platform.persistence.enums.AiSource;
import com.zincoid.nullbot.core.platform.persistence.enums.ChatType;
import com.zincoid.nullbot.core.platform.persistence.po.CmdDisable;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class ServiceIntegrationTests {

    @Autowired
    private GroupOperations groups;
    @Autowired
    private GroupKeywordService keywords;
    @Autowired
    private UserOperations users;
    @Autowired
    private GroupSettingOperations settings;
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
        assertThat(groups.find("g").name()).isEqualTo("Second");
        assertThat(users.find("u").name()).isEqualTo("Second");
    }

    @Test
    void missingRecordsUseDifferentGroupAndPrivateChatDefaults() {
        String id = "missing-identity";
        assertThat(users.find(id)).isNull();
        assertThat(groups.find(id)).isNull();
        expectNotFound(() -> users.getAccess(id));
        expectNotFound(() -> groups.getAccess(id));
        assertThat(users.isBanned(id)).isFalse();
        assertThat(groups.isBanned(id)).isFalse();
        assertThat(users.isPrivateCmdEnabled(id)).isFalse();
        assertThat(users.isPrivateAiChatEnabled(id)).isFalse();
        assertThat(groups.isCmdEnabled(id)).isTrue();
        assertThat(groups.isAiChatEnabled(id)).isTrue();
    }

    @Test
    void identityQueriesReflectOnlyThePermissionsThatChanged() {
        String id = "shared-id";
        users.register(id, "Alice");
        groups.register(id, "Room");
        assertThat(users.getAccess(id)).isEqualTo(Access.NORMAL);
        assertThat(groups.getAccess(id)).isEqualTo(Access.ADMIN);

        users.update(id, "Bob");
        groups.update(id, "Office");
        users.updatePermissions(id, Access.MANAGER, true, false);
        groups.updatePermissions(id, Access.NORMAL, false, true);
        UserView user = users.updatePermissions(id, Access.BANNED, null, true);
        GroupView group = groups.updatePermissions(id, Access.BANNED, null, false);

        assertThat(user).isEqualTo(new UserView(id, "Bob", Access.BANNED, true, true));
        assertThat(group).isEqualTo(new GroupView(id, "Office", Access.BANNED, false, false));
        assertThat(users.isBanned(id)).isTrue();
        assertThat(groups.isBanned(id)).isTrue();
        assertThat(users.isPrivateAiChatEnabled(id)).isTrue();
        assertThat(groups.isAiChatEnabled(id)).isFalse();
        assertThat(users.findAll(List.of("absent", id))).containsExactly(user);
        assertThat(groups.findAll(List.of("absent", id))).containsExactly(group);
        assertThat(users.findAll(List.of())).isEmpty();
        assertThat(groups.findAll(List.of())).isEmpty();

        var page = groups.page(" Office ", 0, 200);
        assertThat(page.page()).isOne();
        assertThat(page.size()).isEqualTo(100);
        assertThat(page.items()).containsExactly(group);
        assertThatThrownBy(() -> page.items().clear()).isInstanceOf(UnsupportedOperationException.class);

        users.delete(id);
        groups.delete(id);
        expectNotFound(() -> users.delete(id));
        expectNotFound(() -> groups.delete(id));
    }

    @Test
    void sqlitePaginationCountsOnlyMatchingRows() {
        users.register("u1", "match");
        users.register("u2", "match");
        users.register("u3", "match");
        users.register("u4", "unrelated");

        var page = users.page("match", 2, 2);

        assertThat(page.total()).isEqualTo(3);
        assertThat(page.items()).extracting(UserView::id).containsExactly("u3");
    }

    @Test
    void configKeysFitThePrimaryKeyAndResolveUnambiguously() {
        for (ConfigKey key : ConfigKey.values()) {
            assertThat(key.getKey()).isNotBlank().hasSizeLessThanOrEqualTo(128);
            assertThat(ConfigKey.find(key.getKey())).isSameAs(key);
            assertThat(ConfigKey.find(key.name())).isSameAs(key);
        }
    }

    @Test
    void configTimestampTracksChangesToTheNormalizedValue(
            @Autowired ConfigService config, @Autowired JdbcTemplate database) {
        String key = ConfigKey.DEFAULT_LANGUAGE.getKey();
        LocalDateTime previous = LocalDateTime.parse("2020-01-02T03:04:05.123");
        database.update("UPDATE config SET updated_at = ? WHERE `key` = ?", previous.toString(), key);

        config.update(key, " ZH ");
        assertThat(config.get(key).updatedAt()).isEqualTo(previous);
        config.update(key, " EN ");
        var changed = config.get(key);
        assertThat(changed.value()).isEqualTo("en");
        assertThat(changed.updatedAt()).isAfter(previous)
                .isEqualTo(changed.updatedAt().truncatedTo(ChronoUnit.MILLIS));
    }

    @Test
    void startupRestoresMissingKeysAndLeavesCustomizedValuesUntouched(
            @Autowired ConfigService config, @Autowired ConfigInitializer initializer) {
        config.update(ConfigKey.CMD_PREFIX, "!");
        config.delete(ConfigKey.AI_CHAT_MAX_TOKENS);
        assertThat(config.get(ConfigKey.AI_CHAT_MAX_TOKENS)).isNull();
        assertThat(config.getInt(ConfigKey.AI_CHAT_MAX_TOKENS)).isEqualTo(1024);

        initializer.run(new DefaultApplicationArguments());
        initializer.run(new DefaultApplicationArguments());

        assertThat(config.getString("CMD_PREFIX")).isEqualTo("!");
        var restored = config.get("ai_chat_max_tokens");
        assertThat(restored.value()).isEqualTo("1024");
        assertThat(restored.updatedAt()).isEqualTo(restored.updatedAt().truncatedTo(ChronoUnit.MILLIS));
        assertThat(config.storedEntries())
                .containsKeys(ConfigKey.CMD_PREFIX.getKey(), ConfigKey.AI_CHAT_MAX_TOKENS.getKey());
    }

    @Test
    void configKeysDistinguishInvalidInputFromMissingRecords(@Autowired ConfigService config) {
        assertThatThrownBy(() -> config.getString(" ")).isInstanceOfSatisfying(BotException.class,
                error -> assertThat(error.kind()).isEqualTo(BotException.Kind.INVALID));
        expectNotFound(() -> config.getString("unknown"));

        config.delete("AI_Chat_Max_Tokens");
        assertThat(config.getInt("ai_chat_max_tokens")).isEqualTo(1024);
        expectNotFound(() -> config.delete("ai_chat_max_tokens"));
    }

    @Test
    void onlyGroupDefaultsArePersistedOnFirstRead(
            @Autowired UserSettingOperations userSettings, @Autowired JdbcTemplate database) {
        String id = "default-settings";
        GroupSettings group = settings.get(id);
        var user = userSettings.get(id);

        assertThat(group.language()).isEqualTo(Language.AUTO);
        assertThat(group.aiEffort()).isEqualTo(Effort.HIGH);
        assertThat(user.privateAiEffort()).isEqualTo(Effort.HIGH);
        assertThat(user.userId()).isEqualTo(id);
        assertThat(group.groupId()).isEqualTo(id);
        assertThat(database.queryForObject(
                "SELECT COUNT(*) FROM group_setting WHERE group_id = ?", Integer.class, id))
                .isOne();
        assertThat(database.queryForObject(
                "SELECT COUNT(*) FROM user_setting WHERE user_id = ?", Integer.class, id))
                .isZero();
    }

    @Test
    void groupUpdatesPreserveUnspecifiedFieldsAndPreviousSnapshots() {
        String id = "group-patch";
        GroupSettings original = GroupSettings.builder(id)
                .language(Language.EN)
                .joinNoticeEnabled(true)
                .leaveNoticeEnabled(false)
                .antiRecallEnabled(true)
                .limitEnabled(false)
                .limitScope(LimitScope.FUNC)
                .limitCapacity(19)
                .limitRefill(7)
                .limitInterval(4)
                .aiPrompt("custom")
                .aiEffort(Effort.LOW)
                .aiAutoChatEnabled(true)
                .aiChatFrequency(0.25)
                .aiInjectionGuardEnabled(false)
                .aiEpisodicMemoryEnabled(true)
                .aiSemanticMemoryEnabled(false)
                .build();
        settings.update(original);
        GroupSettings snapshot = settings.get(id);
        assertThat(snapshot).isEqualTo(original);

        settings.update(GroupSettings.builder(id).aiPrompt("").limitEnabled(true).build());

        assertThat(snapshot.aiPrompt()).isEqualTo("custom");
        assertThat(snapshot.limitEnabled()).isFalse();
        GroupSettings current = settings.get(id);
        assertThat(current.aiPrompt()).isEmpty();
        assertThat(current.limitEnabled()).isTrue();
        assertThat(current).usingRecursiveComparison()
                .ignoringFields("aiPrompt", "limitEnabled")
                .isEqualTo(original);
    }

    @Test
    void userUpdatesRefreshTheFullSnapshotAfterASelectiveWrite(@Autowired UserSettingOperations userSettings) {
        String id = "user-patch";
        UserSettings original = new UserSettings(id, "private", Effort.LOW, false, true, false);
        userSettings.update(original);
        UserSettings snapshot = userSettings.get(id);
        assertThat(snapshot).isEqualTo(original);

        userSettings.update(UserSettings.builder(id)
                .privateAiPrompt("")
                .privateAiSemanticMemoryEnabled(true)
                .build());

        assertThat(snapshot.privateAiPrompt()).isEqualTo("private");
        assertThat(userSettings.get(id)).isEqualTo(new UserSettings(id, "", Effort.LOW, false, true, true));
    }

    @Test
    void groupLanguageOverridesTheGlobalFallback(
            @Autowired LanguageResolver languages,
            @Autowired ConfigService config,
            @Autowired JdbcTemplate database) {
        String id = "language-fallback";
        database.update("UPDATE config SET value = ? WHERE `key` = ?", "invalid", ConfigKey.DEFAULT_LANGUAGE.getKey());
        assertThat(languages.defaultLanguage()).isEqualTo(Language.ZH);
        assertThat(languages.group(id)).isEqualTo(Language.ZH);

        config.update(ConfigKey.DEFAULT_LANGUAGE, "en");
        assertThat(languages.defaultLanguage()).isEqualTo(Language.EN);
        assertThat(languages.group(id)).isEqualTo(Language.EN);
        settings.update(GroupSettings.builder(id).language(Language.ZH).build());
        assertThat(languages.group(id)).isEqualTo(Language.ZH);
        settings.update(GroupSettings.builder(id).language(Language.AUTO).build());
        assertThat(languages.group(id)).isEqualTo(Language.EN);
    }

    @Test
    void changingGroupPolicyReplacesTheRateLimitBucket() {
        String group = "rate-test";
        settings.update(GroupSettings.builder(group).limitCapacity(1).build());
        assertThat(limiter.tryConsume(group, "u", "Echo")).isTrue();
        assertThat(limiter.tryConsume(group, "u", "Echo")).isFalse();

        settings.update(GroupSettings.builder(group).limitCapacity(2).build());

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
    void commandNamesHaveTheSameLimitInRulesAndUsage(@Autowired CmdDisableService rules) {
        String name = "𠮷".repeat(64);
        String tooLong = name + "x";
        var keyword = keywords.add("g", "hello", name, null);
        assertThat(keywords.listEnabled("g").getFirst().getCmd()).isEqualTo(name);
        rules.addGroup("g", "u", name, null);
        assertThat(rules.findGroup("g", "u", name).getCmd()).isEqualTo(name);
        usage.increase(ChatType.PRIVATE, "u", "u", name);
        assertThat(usage.total("u")).isOne();

        assertThatThrownBy(() -> keywords.add("g", "other", tooLong, null)).isInstanceOf(BotException.class);
        assertThatThrownBy(() -> keywords.update("g", keyword.getId(), "hello", tooLong, null))
                .isInstanceOf(BotException.class);
        assertThatThrownBy(() -> rules.addPrivate("u", tooLong, null)).isInstanceOf(BotException.class);
        assertThatThrownBy(() -> usage.increase(ChatType.PRIVATE, "u", "u", tooLong))
                .isInstanceOf(BotException.class);
    }

    @Test
    void usageSeparatesUsersAtTheIdLimitAndChecksThePrivateCaller() {
        String id = "u".repeat(64);
        String otherId = "u".repeat(63) + "v";
        usage.increase(ChatType.GROUP, id, id, "Echo");
        usage.increase(ChatType.PRIVATE, id, id, "Echo");
        usage.increase(ChatType.GROUP, id, otherId, "Echo");
        assertThat(usage.total(id)).isEqualTo(2);
        assertThat(usage.total(otherId)).isOne();
        assertThatThrownBy(() -> usage.increase(ChatType.PRIVATE, "u", "U", "Echo"))
                .isInstanceOf(BotException.class);
        assertThatThrownBy(() -> usage.increase(ChatType.GROUP, id + "x", "u", "Echo"))
                .isInstanceOf(BotException.class);
        assertThatThrownBy(() -> usage.increase(ChatType.GROUP, "g", id + "x", "Echo"))
                .isInstanceOf(BotException.class);
    }

    @Test
    void aiUsageChecksTheSourceCallerAndTokensBeforeWriting() {
        assertThatThrownBy(() -> aiUsage.increase(ChatType.PRIVATE, "u", "u", AiSource.GROUP_AUTO_CHAT, 1, 1))
                .isInstanceOf(BotException.class);
        assertThatThrownBy(() -> aiUsage.increase(ChatType.GROUP, "g", "u", AiSource.PRIVATE_POKE, 1, 1))
                .isInstanceOf(BotException.class);
        assertThatThrownBy(() -> aiUsage.increase(ChatType.PRIVATE, "u", "v", AiSource.PRIVATE_CHAT, 1, 1))
                .isInstanceOf(BotException.class);
        assertThatThrownBy(() -> aiUsage.increase(ChatType.GROUP, "g", "u", AiSource.COMPACT, 1, 1))
                .isInstanceOf(BotException.class);
        assertThatThrownBy(() -> aiUsage.increase(ChatType.GROUP, "g", AiSource.GROUP_CHAT, 1, 1))
                .isInstanceOf(BotException.class);
        assertThatThrownBy(() -> aiUsage.increase(ChatType.GROUP, "g", "u", AiSource.GROUP_CHAT, -1, 0))
                .isInstanceOf(BotException.class);
        assertThatThrownBy(() -> aiUsage.increase(ChatType.PRIVATE, "u", AiSource.COMPACT, 0, -1))
                .isInstanceOf(BotException.class);
        assertThatThrownBy(() -> aiUsage.increase(ChatType.GROUP, "g".repeat(65), AiSource.COMPACT, 0, 0))
                .isInstanceOf(BotException.class);
        assertThatThrownBy(() -> aiUsage.increase(ChatType.GROUP, "g", "u".repeat(65), AiSource.GROUP_POKE, 0, 0))
                .isInstanceOf(BotException.class);
        assertThat(aiUsage.total()).isEqualTo(new AiUsageService.Total(0, 0, 0));
    }

    @Test
    void compactionKeepsItsChatAndUsesTheSystemAccount(@Autowired JdbcTemplate database) {
        String id = "u".repeat(64);
        aiUsage.increase(ChatType.PRIVATE, id, id, AiSource.PRIVATE_CHAT, null, 3);
        aiUsage.increase(ChatType.PRIVATE, id, id, AiSource.PRIVATE_POKE, 5, null);
        aiUsage.increase(ChatType.PRIVATE, id, AiSource.COMPACT, 0, 0);
        aiUsage.increase(ChatType.GROUP, id, AiSource.COMPACT, null, null);

        assertThat(aiUsage.total()).isEqualTo(new AiUsageService.Total(4, 5, 3));
        assertThat(database.queryForList("""
                SELECT chat_type FROM ai_usage
                WHERE target_id = ? AND user_id = 'System' AND source = ?
                ORDER BY chat_type
                """, Integer.class, id, AiSource.COMPACT.getValue())).containsExactly(0, 1);
    }

    @Test
    void compactionCountsTowardGroupAndTokenTotalsButNotUserActivity() {
        LocalDate today = LocalDate.now();
        aiUsage.increase(ChatType.GROUP, "g", "u", AiSource.GROUP_CHAT, 12, 5);
        aiUsage.increase(ChatType.GROUP, "g", AiSource.COMPACT, 20, 3);

        var stats = aiUsage.stats(today, today, 1);
        assertThat(aiUsage.total()).isEqualTo(new AiUsageService.Total(2, 32, 8));
        assertThat(stats.total()).isEqualTo(2);
        assertThat(stats.inputTokens()).isEqualTo(32);
        assertThat(stats.outputTokens()).isEqualTo(8);
        assertThat(stats.users()).isOne();
        assertThat(stats.groups()).isOne();
        assertThat(stats.daily()).containsExactly(new AiUsageService.Daily(today, 2, 32, 8));
        assertThat(stats.topUsers()).containsExactly(new AiUsageService.Rank("u", 1, 12, 5));
        assertThat(stats.triggers()).containsExactlyInAnyOrder(
                new AiUsageService.Rank("group_chat", 1, 12, 5),
                new AiUsageService.Rank("compact", 1, 20, 3));
        assertThat(stats.topGroups()).containsExactly(new AiUsageService.Rank("g", 2, 32, 8));
    }

    @Test
    void privateCompactionAloneHasNoActiveUsersOrGroups() {
        LocalDate today = LocalDate.now();
        aiUsage.increase(ChatType.PRIVATE, "u", AiSource.COMPACT, 20, 3);

        var stats = aiUsage.stats(today, today, 10);
        assertThat(stats.users()).isZero();
        assertThat(stats.groups()).isZero();
        assertThat(stats.topUsers()).isEmpty();
        assertThat(stats.topGroups()).isEmpty();
        assertThat(stats.daily()).containsExactly(new AiUsageService.Daily(today, 1, 20, 3));
    }

    @Test
    void groupAndPrivateRestrictionsAreIndependent(@Autowired CmdDisableService rules) {
        var member = rules.addGroup("1", "1", "Echo", Duration.ofHours(1));
        var group = rules.addGroup("1", CmdDisableService.WHOLE_GROUP, "Echo", null);
        var user = rules.addPrivate("1", "Echo", null);

        assertThat(rules.listGroup("1")).extracting(CmdDisable::getId).containsExactly(group.getId(), member.getId());
        assertThat(rules.listPrivate("1")).extracting(CmdDisable::getId).containsExactly(user.getId());
        assertThat(rules.addPrivate("1", "Echo", Duration.ofMinutes(1)).getExpiresAt()).isNull();
        assertThat(rules.removeGroup("1", "1", "Echo")).isTrue();
        assertThat(rules.removeGroup("1", "1", "Echo")).isFalse();
        assertThat(rules.findPrivate("1", "Echo")).isEqualTo(user);
        assertThat(rules.findGroup("1", CmdDisableService.WHOLE_GROUP, "Echo")).isEqualTo(group);
    }

    @Test
    void expiredRuleCanBeRenewedAndMadePermanent(@Autowired CmdDisableService rules) {
        // MySQL 的秒级 DATETIME 可能向上取整，固定使用已过期的规则。
        var expired = rules.addPrivate("u", "Echo", Duration.ofSeconds(-1));
        assertThat(rules.listPrivate("u")).isEmpty();
        assertThat(rules.findPrivate("u", "Echo")).isNull();

        var renewed = rules.addPrivate("u", "Echo", Duration.ofMinutes(1));
        assertThat(renewed.getId()).isEqualTo(expired.getId());
        assertThat(rules.findPrivate("u", "Echo").getExpiresAt()).isNotNull();
        rules.addPrivate("u", "Echo", null);
        assertThat(rules.findPrivate("u", "Echo").getExpiresAt()).isNull();
        assertThat(rules.removePrivate("u", "Echo")).isTrue();
    }

    @Test
    void keywordChangesStayInTheOwningGroup() {
        var rule = keywords.add("a", "hi", "Echo", List.of("first"));
        Long id = rule.getId();
        keywords.add("b", "hi", "Echo", List.of("second"));
        assertThatThrownBy(() -> keywords.add("a", "hi", "Help", null))
                .isInstanceOfSatisfying(BotException.class,
                        error -> assertThat(error.kind()).isEqualTo(BotException.Kind.CONFLICT));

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
