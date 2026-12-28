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

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class CmdDispatcherTests {

    private final BotClient client = mock(BotClient.class);

    @Autowired
    private CmdDispatcher dispatcher;
    @Autowired
    private CmdRegistry registry;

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
    void groupAliasAndPrivateCommandReplyToTheirOrigin(@Autowired UserService users) {
        assertThat(registry.get("回响")).isSameAs(registry.get("eChO"));
        assertThat(registry.get("回响").name()).isEqualTo("Echo");
        assertThat(registry.get("Echo").getAccess()).isEqualTo(Access.NORMAL);
        dispatchGroup("echo-room", "#回响 hello world");
        verify(client).sendGroupMsg("echo-room", MsgContent.of("hello world"));

        users.updatePermissions("sender", Access.NORMAL, true, false);
        dispatcher.dispatch(client, new PrivateMsgEvent(
                "bot", "sender", "id", "Sender", MsgContent.of("#eChO ping"), false));
        verify(client).sendPrivateMsg("sender", MsgContent.of("ping"));
    }

    @Test
    void privateHelpDoesNotRunTheCommandOrIncrementUsage(
            @Autowired UserService users, @Autowired CmdUsageService usage) {
        dispatchGroup("registration", "#Echo --help");
        users.updatePermissions("sender", Access.NORMAL, true, false);
        long before = usage.total("sender");
        dispatcher.dispatch(client, new PrivateMsgEvent(
                "bot", "sender", "id", "Sender", MsgContent.of("#Echo -H"), false));

        verify(client).sendPrivateMsg("sender", MsgContent.of("⚠️ 私聊中无法查看帮助"));
        assertThat(usage.total("sender")).isEqualTo(before);
    }

    @Test
    void keywordsKeepTheirAccessPolicyAndPassAllResolvedArguments(
            @Autowired GroupKeywordService keywords, @Autowired KeywordMiddleware middleware) {
        var command = new RestrictedCmd();
        registry.register(List.of(command));
        try {
            String group = "keyword-room";
            dispatchGroup(group, "#RestrictedTest first");
            verify(client).sendGroupMsg(group, MsgContent.of("🚫 权限不足：需要 2，当前 0"));
            keywords.add(group, "hello", "RestrictedTest", List.of("{userId}", "--room={groupId}", "last"));
            var event = new GroupMsgEvent("bot", group, "sender", "id", "Sender", MsgContent.of("hello"), false);
            middleware.handle(client, event, new MiddlewareChain(List.of()));

            verify(client).sendGroupMsg(group, MsgContent.of("sender/keyword-room/last"));
        } finally {
            registry.unregister(List.of(command));
        }
    }

    @Test
    void aPermanentDisableUsesTheSameStateInTheConfirmationAndNotice(@Autowired UserService users) {
        String group = "disabled-room";
        dispatchGroup(group, "#Echo --help");
        users.updatePermissions("sender", Access.MANAGER, null, null);
        dispatchGroup(group, "#Echo --ban");
        verify(client).sendGroupMsg(group, MsgContent.of("✅ 已禁用 Echo（整群，永久）"));
        dispatchGroup(group, "#Echo blocked");
        verify(client).sendGroupMsg(group, MsgContent.of("🚫 该指令在本群已被禁用（永久）"));
        dispatchGroup(group, "#Echo --unban");
        dispatchGroup(group, "#Echo allowed");
        verify(client).sendGroupMsg(group, MsgContent.of("allowed"));
    }

    @Test
    void permissionChecksRunBeforeHelp() {
        assertThat(registry.get("禁言").getAccess()).isEqualTo(Access.MANAGER);
        dispatchGroup("restricted-room", "#Mute --help");
        verify(client).sendGroupMsg("restricted-room", MsgContent.of("🚫 权限不足：需要 1，当前 0"));
    }

    @Test
    void defaultCommandHelpAndUnsupportedEventsStayLocalized(@Autowired UserService users) {
        var command = new EmptyCmd();
        assertThat(command.getHelp(Language.ZH)).isEqualTo("暂无帮助");
        assertThat(command.getHelp(Language.EN)).isEqualTo("No help available");

        registry.register(List.of(command));
        try {
            dispatchGroup("empty-room", "#EmptyTest");
            verify(client).sendGroupMsg("empty-room", MsgContent.of("⚠️ 警告：指令不支持群消息事件"));
            users.updatePermissions("sender", Access.NORMAL, true, false);
            dispatcher.dispatch(client, new PrivateMsgEvent(
                    "bot", "sender", "id", "Sender", MsgContent.of("#EmptyTest"), false));
            verify(client).sendPrivateMsg("sender", MsgContent.of("⚠️ 警告：指令不支持私聊消息事件"));
        } finally {
            registry.unregister(List.of(command));
        }
    }

    @Test
    void failureRepliesKeepTheCauseAndUseTheGroupLanguage(@Autowired GroupSettingService settings) {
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
    void unexpectedCommandFailuresUseALocalizedReply() {
        when(client.sendGroupMsg("unexpected", MsgContent.of("ping")))
                .thenThrow(new IllegalStateException("implementation detail"));

        dispatchGroup("unexpected", "#Echo ping");

        verify(client).sendGroupMsg("unexpected", MsgContent.of("❌ 处理失败，请稍后重试"));
    }

    @Test
    void helpAndWarningsUseTheGroupLanguage(@Autowired GroupSettingService settings) {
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

    private void dispatchGroup(String groupId, String message) {
        when(client.getGroupInfo(groupId)).thenReturn(new GroupInfo(groupId, "Room"));
        dispatcher.dispatch(client, new GroupMsgEvent("bot", groupId, "sender", "id", "Sender",
                MsgContent.of(message), false));
    }

    @CmdMapping("RestrictedTest")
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
}
