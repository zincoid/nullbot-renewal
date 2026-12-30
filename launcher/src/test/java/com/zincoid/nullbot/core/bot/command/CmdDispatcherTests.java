package com.zincoid.nullbot.core.bot.command;

import com.zincoid.nullbot.api.cmd.Cmd;
import com.zincoid.nullbot.api.cmd.CmdArgs;
import com.zincoid.nullbot.api.cmd.CmdContext;
import com.zincoid.nullbot.api.cmd.CmdMapping;
import com.zincoid.nullbot.api.exception.BotException;
import com.zincoid.nullbot.api.model.Access;
import com.zincoid.nullbot.api.model.GroupSettings;
import com.zincoid.nullbot.api.model.Language;
import com.zincoid.nullbot.core.bot.command.handler.AccessHandler;
import com.zincoid.nullbot.core.bot.command.handler.CmdHandler;
import com.zincoid.nullbot.core.bot.command.handler.DisableRuleCheckHandler;
import com.zincoid.nullbot.core.bot.command.handler.DisableRuleUpdateHandler;
import com.zincoid.nullbot.core.bot.command.handler.HelpHandler;
import com.zincoid.nullbot.core.bot.command.handler.RateLimitHandler;
import com.zincoid.nullbot.core.bot.command.handler.RunHandler;
import com.zincoid.nullbot.core.bot.command.handler.UsageHandler;
import com.zincoid.nullbot.core.bot.middleware.KeywordMiddleware;
import com.zincoid.nullbot.core.bot.middleware.MiddlewareChain;
import com.zincoid.nullbot.core.module.config.GroupSettingService;
import com.zincoid.nullbot.core.module.identity.GroupService;
import com.zincoid.nullbot.core.module.identity.UserService;
import com.zincoid.nullbot.core.module.rule.CmdDisableService;
import com.zincoid.nullbot.core.module.rule.GroupKeywordService;
import com.zincoid.nullbot.core.module.usage.CmdUsageService;
import com.zincoid.nullbot.spi.SpiException;
import com.zincoid.nullbot.spi.event.GroupMsgEvent;
import com.zincoid.nullbot.spi.event.PrivateMsgEvent;
import com.zincoid.nullbot.spi.model.GroupInfo;
import com.zincoid.nullbot.spi.model.MsgContent;
import com.zincoid.nullbot.spi.port.BotClient;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class CmdDispatcherTests {

    private static final String NAME_64 = "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef";
    private static final String NAME_128 = NAME_64 + NAME_64;

    private final BotClient client = mock(BotClient.class);

    @Autowired
    private CmdDispatcher dispatcher;
    @Autowired
    private CmdRegistry registry;
    @Autowired
    private GroupService groups;

    @Test
    void registrationChecksAllNamesBeforePublishingTheBatch() {
        var command = new LongNameCmd();
        var local = new CmdRegistry(new CmdProperties(), List.of(command));
        assertThat(local.get(NAME_128)).isSameAs(command);
        assertThatThrownBy(() -> new CmdRegistry(new CmdProperties(), List.of(new InvalidNameCmd())))
                .isInstanceOf(BotException.class);
        for (Cmd invalid : List.of(new InvalidAliasCmd(), new InvalidCanonicalCmd())) {
            assertThatThrownBy(() -> local.register(List.of(new EmptyCmd(), invalid)))
                    .isInstanceOf(BotException.class);
            assertThat(local.get("EmptyTest")).isNull();
            assertThat(local.getNames()).containsExactly(NAME_128);
        }
    }

    @Test
    void handlersCheckPermissionsAndRulesBeforeCountingUsage(@Autowired List<CmdHandler> handlers) {
        assertThat(handlers).hasExactlyElementsOfTypes(
                AccessHandler.class, HelpHandler.class, DisableRuleUpdateHandler.class, DisableRuleCheckHandler.class,
                RateLimitHandler.class, UsageHandler.class, RunHandler.class);
    }

    @Test
    void helpAndBlockedCommandsDoNotCountAsExecutions(
            @Autowired CmdDisableService rules, @Autowired CmdUsageService usage) {
        String room = "usage-room";
        enableCommands(room, Access.NORMAL);
        long before = usage.total("sender");
        rules.addGroup(room, CmdDisableService.WHOLE_GROUP, "Echo", null);

        dispatchGroup(room, "#Echo --help");
        verify(client).sendGroupMsg(room, MsgContent.of(registry.get("Echo").getHelp(Language.ZH)));
        dispatchGroup(room, "#回响 blocked");
        assertThat(usage.total("sender")).isEqualTo(before);

        rules.removeGroup(room, CmdDisableService.WHOLE_GROUP, "Echo");
        dispatchGroup(room, "#Echo allowed");
        verify(client).sendGroupMsg(room, MsgContent.of("allowed"));
        assertThat(usage.total("sender")).isEqualTo(before + 1);
    }

    @Test
    void groupAliasAndPrivateCommandReplyToTheirOrigin(
            @Autowired UserService users, @Autowired CmdUsageService usage) {
        assertThat(registry.get("回响")).isSameAs(registry.get("eChO"));
        assertThat(registry.get("回响").name()).isEqualTo("Echo");
        assertThat(registry.get("Echo").getAccess()).isEqualTo(Access.NORMAL);
        enableCommands("echo-room", Access.NORMAL);
        dispatchGroup("echo-room", "#回响 hello world");
        verify(client).sendGroupMsg("echo-room", MsgContent.of("hello world"));

        users.updatePermissions("sender", Access.NORMAL, true, false);
        dispatchPrivate("#eChO ping");
        verify(client).sendPrivateMsg("sender", MsgContent.of("ping"));
        LocalDate today = LocalDate.now();
        assertThat(usage.stats(today, today, 10).cmds()).containsExactly(new CmdUsageService.Rank("Echo", 2));
    }

    @Test
    void privateHelpDoesNotRunTheCommandOrIncrementUsage(
            @Autowired UserService users, @Autowired CmdUsageService usage) {
        users.register("sender", "Sender");
        users.updatePermissions("sender", Access.NORMAL, true, false);
        long before = usage.total("sender");
        dispatchPrivate("#Echo -H");

        verify(client).sendPrivateMsg("sender", MsgContent.of("⚠️ 私聊中无法查看帮助"));
        assertThat(usage.total("sender")).isEqualTo(before);
    }

    @Test
    void keywordsKeepTheirAccessPolicyAndPassAllResolvedArguments(
            @Autowired GroupKeywordService keywords, @Autowired KeywordMiddleware middleware,
            @Autowired CmdUsageService usage) {
        var command = new RestrictedCmd();
        registry.register(List.of(command));
        try {
            String group = "keyword-room";
            enableCommands(group, Access.ADMIN);
            dispatchGroup(group, "#RestrictedTest first");
            verify(client).sendGroupMsg(group, MsgContent.of("🚫 权限不足：需要 2，当前 0"));
            assertThat(usage.total("sender")).isZero();
            keywords.add(group, "hello", NAME_128, List.of("{userId}", "--room={groupId}", "last"));
            var event = new GroupMsgEvent("bot", group, "sender", "id", "Sender", MsgContent.of("hello"), false);
            groups.delete(group);
            middleware.handle(client, event, new MiddlewareChain(List.of()));
            assertThat(groups.getAccess(group)).isEqualTo(Access.NORMAL);
            assertThat(groups.isCmdEnabled(group)).isFalse();
            assertThat(usage.total("sender")).isZero();

            groups.updatePermissions(group, Access.NORMAL, true, null);
            middleware.handle(client, event, new MiddlewareChain(List.of()));
            verify(client).sendGroupMsg(group, MsgContent.of("sender/keyword-room/last"));
            LocalDate today = LocalDate.now();
            assertThat(usage.stats(today, today, 10).cmds())
                    .containsExactly(new CmdUsageService.Rank("RestrictedTest", 1));
        } finally {
            registry.unregister(List.of(command));
        }
    }

    @Test
    void keywordSubstringsAreCaseSensitiveAndDispatchedInRuleOrder(
            @Autowired GroupKeywordService keywords, @Autowired KeywordMiddleware middleware,
            @Autowired GroupSettingService settings, @Autowired CmdUsageService usage) {
        String room = "ordered-keywords";
        enableCommands(room, Access.NORMAL);
        settings.update(GroupSettings.builder(room).limitEnabled(false).build());
        when(client.getGroupInfo(room)).thenReturn(new GroupInfo(room, "Room"));
        keywords.add(room, "end", "回响", List.of("first"));
        var disabled = keywords.add(room, "Hi", "Echo", List.of("disabled"));
        keywords.setEnabled(room, disabled.getId(), false);
        keywords.add(room, "start", "eChO", List.of("second"));
        keywords.add(room, "END!", "Echo", List.of("wrong case"));
        var event = new GroupMsgEvent("bot", room, "sender", "msg", "Sender",
                MsgContent.of("start Hi end!"), false);

        assertThat(new MiddlewareChain(List.of(middleware)).process(client, event)).isFalse();
        var replies = inOrder(client);
        replies.verify(client).sendGroupMsg(room, MsgContent.of("first"));
        replies.verify(client).sendGroupMsg(room, MsgContent.of("second"));
        assertThat(usage.total("sender")).isEqualTo(2);
    }

    @Test
    void rateLimitedCallsDoNotCountButUsageCountsItself(
            @Autowired GroupSettingService settings, @Autowired CmdUsageService usage) {
        enableCommands("limited", Access.NORMAL);
        enableCommands("usage-card", Access.NORMAL);
        settings.update(GroupSettings.builder("limited").limitCapacity(1).build());
        dispatchGroup("limited", "#Echo first");
        dispatchGroup("limited", "#Echo second");
        verify(client).sendGroupMsg("limited", MsgContent.of("⚠️ 请求过于频繁"));
        assertThat(usage.total("sender")).isOne();
        dispatchGroup("usage-card", "#Usage");
        assertThat(usage.total("sender")).isEqualTo(2);
    }

    @Test
    void disableConfirmationAndNoticeRespectTheStoredPermanentRule(@Autowired UserService users) {
        String group = "disabled-room";
        enableCommands(group, Access.NORMAL);
        users.register("sender", "Sender");
        users.updatePermissions("sender", Access.MANAGER, null, null);
        dispatchGroup(group, "#Echo --ban");
        dispatchGroup(group, "#回响 -B --temp=30m");
        verify(client, times(2)).sendGroupMsg(group, MsgContent.of("✅ 已禁用 Echo（整群，永久）"));
        dispatchGroup(group, "#Echo blocked");
        verify(client).sendGroupMsg(group, MsgContent.of("🚫 该指令在本群已被禁用（永久）"));
        dispatchGroup(group, "#Echo --unban");
        dispatchGroup(group, "#Echo allowed");
        verify(client).sendGroupMsg(group, MsgContent.of("allowed"));
    }

    @Test
    void disableMemberTakesPriorityUntilRemovedOrExpired(
            @Autowired UserService users, @Autowired CmdDisableService rules) {
        String group = "member-rules";
        enableCommands(group, Access.NORMAL);
        users.register("sender", "Sender");
        users.updatePermissions("sender", Access.MANAGER, null, null);
        dispatchGroup(group, "#回响 -B");
        dispatchGroup(group, "#eChO -B --user=sender");
        dispatchGroup(group, "#Echo first");
        dispatchGroup(group, "#回响 -U --user=sender");
        dispatchGroup(group, "#Echo second");
        rules.addGroup(group, "sender", "Echo", Duration.ZERO);
        dispatchGroup(group, "#回响 third");
        dispatchGroup(group, "#回响 -U");
        dispatchGroup(group, "#Echo fourth");

        var replies = inOrder(client);
        replies.verify(client).sendGroupMsg(group, MsgContent.of("🚫 你已被禁止使用该指令（永久）"));
        replies.verify(client).sendGroupMsg(group, MsgContent.of("✅ 已启用 Echo（用户 sender）"));
        replies.verify(client, times(2)).sendGroupMsg(group, MsgContent.of("🚫 该指令在本群已被禁用（永久）"));
        replies.verify(client).sendGroupMsg(group, MsgContent.of("fourth"));
    }

    @Test
    void disablePrivateCommandsUseTheCanonicalNameAndRejectWildcards(
            @Autowired UserService users, @Autowired CmdDisableService rules) {
        users.register("sender", "Sender");
        users.updatePermissions("sender", Access.ADMIN, true, false);
        dispatchPrivate("#回响 -B --user=*");
        verify(client).sendPrivateMsg("sender", MsgContent.of("⚠️ 警告：私聊用户 ID 不能为 *"));
        dispatchPrivate("#回响 -B --user=sender");
        assertThat(rules.listPrivate("sender")).singleElement()
                .satisfies(rule -> assertThat(rule.getCmd()).isEqualTo("Echo"));
        dispatchPrivate("#Echo blocked");
        verify(client).sendPrivateMsg("sender", MsgContent.of("🚫 你已被禁止使用该指令（永久）"));
        dispatchPrivate("#eChO -U --user=sender");
        dispatchPrivate("#Echo allowed");
        verify(client).sendPrivateMsg("sender", MsgContent.of("allowed"));
    }

    @Test
    void permissionChecksRunBeforeHelp() {
        assertThat(registry.get("禁言").getAccess()).isEqualTo(Access.MANAGER);
        enableCommands("restricted-room", Access.MANAGER);
        dispatchGroup("restricted-room", "#Mute --help");
        verify(client).sendGroupMsg("restricted-room", MsgContent.of("🚫 权限不足：需要 1，当前 0"));
    }

    @Test
    void anAdminCannotExceedTheGroupAccessLevel(@Autowired UserService users) {
        enableCommands("normal-room", Access.NORMAL);
        users.register("sender", "Sender");
        users.updatePermissions("sender", Access.ADMIN, null, null);
        dispatchGroup("normal-room", "#Mute --help");
        verify(client).sendGroupMsg("normal-room", MsgContent.of("🚫 群权限不足：需要 1，当前 0"));
    }

    @Test
    void defaultCommandHelpAndUnsupportedEventsStayLocalized(@Autowired UserService users) {
        var command = new EmptyCmd();
        assertThat(command.getHelp(Language.ZH)).isEqualTo("暂无帮助");
        assertThat(command.getHelp(Language.EN)).isEqualTo("No help available");

        registry.register(List.of(command));
        try {
            enableCommands("empty-room", Access.NORMAL);
            dispatchGroup("empty-room", "#EmptyTest");
            verify(client).sendGroupMsg("empty-room", MsgContent.of("⚠️ 警告：指令不支持群消息事件"));
            users.updatePermissions("sender", Access.NORMAL, true, false);
            dispatchPrivate("#EmptyTest");
            verify(client).sendPrivateMsg("sender", MsgContent.of("⚠️ 警告：指令不支持私聊消息事件"));
        } finally {
            registry.unregister(List.of(command));
        }
    }

    @Test
    void failureRepliesKeepTheCauseAndUseTheGroupLanguage(@Autowired GroupSettingService settings) {
        enableCommands("error-en", Access.NORMAL);
        enableCommands("error-zh", Access.NORMAL);
        settings.update(GroupSettings.builder("error-en").language(Language.EN).build());
        when(client.sendGroupMsg("error-en", MsgContent.of("ping")))
                .thenThrow(SpiException.failure("adapter detail"));
        when(client.sendGroupMsg("error-zh", MsgContent.of("ping")))
                .thenThrow(BotException.internal("host detail"));

        dispatchGroup("error-en", "#Echo ping");
        dispatchGroup("error-zh", "#Echo ping");

        verify(client).sendGroupMsg("error-en", MsgContent.of("❌ Error: adapter detail"));
        verify(client).sendGroupMsg("error-zh", MsgContent.of("❌ 错误：host detail"));
    }

    @Test
    void unexpectedCommandFailuresUseALocalizedReply(@Autowired CmdUsageService usage) {
        enableCommands("unexpected", Access.NORMAL);
        when(client.sendGroupMsg("unexpected", MsgContent.of("ping")))
                .thenThrow(new IllegalStateException("implementation detail"));

        dispatchGroup("unexpected", "#Echo ping");

        verify(client).sendGroupMsg("unexpected", MsgContent.of("❌ 处理失败，请稍后重试"));
        assertThat(usage.total("sender")).isOne();
    }

    @Test
    void helpAndWarningsUseTheGroupLanguage(@Autowired GroupSettingService settings) {
        enableCommands("english-room", Access.NORMAL);
        enableCommands("chinese-room", Access.NORMAL);
        settings.update(GroupSettings.builder("english-room").language(Language.EN).build());
        dispatchGroup("english-room", "#Echo --help");
        dispatchGroup("english-room", "#Echo");
        dispatchGroup("chinese-room", "#Echo -H");
        dispatchGroup("chinese-room", "#Echo");

        Cmd echo = registry.get("Echo");
        assertThat(echo.getHelp(Language.EN)).contains("Usage: Echo <text>");
        assertThat(echo.getHelp(Language.ZH)).contains("用法：Echo <文本>");
        verify(client).sendGroupMsg("english-room", MsgContent.of(echo.getHelp(Language.EN)));
        verify(client).sendGroupMsg("english-room", MsgContent.of("⚠️ Warn: Missing argument"));
        verify(client).sendGroupMsg("chinese-room", MsgContent.of(echo.getHelp(Language.ZH)));
        verify(client).sendGroupMsg("chinese-room", MsgContent.of("⚠️ 警告：缺少参数"));
    }

    private void enableCommands(String groupId, Access access) {
        groups.register(groupId, "Room");
        groups.updatePermissions(groupId, access, true, null);
    }

    private void dispatchGroup(String groupId, String message) {
        when(client.getGroupInfo(groupId)).thenReturn(new GroupInfo(groupId, "Room"));
        dispatcher.dispatch(client, new GroupMsgEvent("bot", groupId, "sender", "id", "Sender",
                MsgContent.of(message), false));
    }

    private void dispatchPrivate(String message) {
        dispatcher.dispatch(client, new PrivateMsgEvent(
                "bot", "sender", "id", "Sender", MsgContent.of(message), false));
    }

    @CmdMapping({"RestrictedTest", NAME_128})
    private static class RestrictedCmd implements Cmd {

        @Override
        public Access getAccess() {
            return Access.ADMIN;
        }

        @Override
        public void run(CmdContext ctx, GroupMsgEvent event, CmdArgs args) {
            ctx.send(args.next() + "/" + args.getOpt("room", null) + "/" + args.next());
        }
    }

    @CmdMapping("EmptyTest")
    private static class EmptyCmd implements Cmd {
    }

    @CmdMapping(NAME_128)
    private static class LongNameCmd implements Cmd {
    }

    @CmdMapping(NAME_128 + "x")
    private static class InvalidNameCmd implements Cmd {
    }

    @CmdMapping({"AliasTest", NAME_128 + "x"})
    private static class InvalidAliasCmd implements Cmd {
    }

    @CmdMapping("OverrideTest")
    private static class InvalidCanonicalCmd implements Cmd {

        @Override
        public String name() {
            return NAME_128 + "x";
        }
    }
}
