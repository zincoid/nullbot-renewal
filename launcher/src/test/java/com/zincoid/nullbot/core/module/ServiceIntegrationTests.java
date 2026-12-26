package com.zincoid.nullbot.core.module;

import com.zincoid.nullbot.core.module.common.GroupService;
import com.zincoid.nullbot.core.module.common.UserService;
import com.zincoid.nullbot.core.module.setting.GroupRateLimiter;
import com.zincoid.nullbot.core.module.setting.GroupSettingService;
import com.zincoid.nullbot.core.module.system.CmdUsageService;
import com.zincoid.nullbot.core.platform.persistence.enums.ChatType;
import com.zincoid.nullbot.core.platform.persistence.po.GroupSetting;
import com.zincoid.nullbot.core.platform.persistence.po.User;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class ServiceIntegrationTests {

    @Autowired
    private GroupService groups;
    @Autowired
    private UserService users;
    @Autowired
    private GroupSettingService settings;
    @Autowired
    private GroupRateLimiter limiter;
    @Autowired
    private CmdUsageService usage;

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
    void settingChangesTakeEffectEvenWhenMadeThroughPluginApi() {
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
}
