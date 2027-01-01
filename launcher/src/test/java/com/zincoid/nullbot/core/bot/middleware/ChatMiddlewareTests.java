package com.zincoid.nullbot.core.bot.middleware;

import com.zincoid.nullbot.api.exception.BotException;
import com.zincoid.nullbot.api.model.Access;
import com.zincoid.nullbot.api.model.GroupSettings;
import com.zincoid.nullbot.api.model.GroupView;
import com.zincoid.nullbot.console.controller.GroupController;
import com.zincoid.nullbot.console.dto.GroupUpdate;
import com.zincoid.nullbot.core.bot.BotDispatcher;
import com.zincoid.nullbot.core.bot.account.BotSessionHolder;
import com.zincoid.nullbot.core.bot.aichat.ChatPipeline;
import com.zincoid.nullbot.core.bot.command.CmdDispatcher;
import com.zincoid.nullbot.core.module.config.ConfigKey;
import com.zincoid.nullbot.core.module.config.ConfigService;
import com.zincoid.nullbot.core.module.config.GroupSettingService;
import com.zincoid.nullbot.core.module.content.MessageService;
import com.zincoid.nullbot.core.module.identity.GroupService;
import com.zincoid.nullbot.core.module.identity.UserService;
import com.zincoid.nullbot.core.module.usage.CmdUsageService;
import com.zincoid.nullbot.core.platform.persistence.enums.AiSource;
import com.zincoid.nullbot.spi.event.GroupJoinEvent;
import com.zincoid.nullbot.spi.event.GroupMsgEvent;
import com.zincoid.nullbot.spi.event.PrivateMsgEvent;
import com.zincoid.nullbot.spi.model.GroupInfo;
import com.zincoid.nullbot.spi.model.MsgContent;
import com.zincoid.nullbot.spi.port.BotClient;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.only;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class ChatMiddlewareTests {

    @Autowired
    private ChatMiddleware chat;
    @Autowired
    private UserService users;
    @Autowired
    private GroupService groups;
    @Autowired
    private ConfigService config;
    @MockitoBean
    private ChatPipeline pipeline;

    @Test
    void redeliveryStopsBeforeCommandsChatAndUsage(
            @Autowired List<Middleware> middlewares, @Autowired CmdDispatcher commands,
            @Autowired CmdUsageService usage, @Autowired MessageService history,
            @Autowired GroupSettingService settings) {
        var client = mock(BotClient.class);
        var sessions = new BotSessionHolder();
        sessions.online("bot", client);
        var dispatcher = new BotDispatcher(sessions, groups, users, middlewares, commands);
        groups.register("room", "Room");
        groups.updatePermissions("room", Access.NORMAL, true, true);
        settings.update(GroupSettings.builder("room").limitEnabled(false).build());
        when(client.getGroupInfo("room")).thenReturn(new GroupInfo("room", "Room"));
        var echo = new GroupMsgEvent("bot", "room", "alice", "cmd", "Alice", MsgContent.of("#Echo hi"), false);
        var mention = new GroupMsgEvent("bot", "room", "alice", "chat", "Alice", MsgContent.of("Hi"), true);
        when(pipeline.chat(client, mention, AiSource.GROUP_CHAT)).thenReturn(true);

        for (var event : List.of(echo, echo, mention, mention)) {
            dispatcher.handle(client, event);
        }
        dispatcher.handle(client, new GroupMsgEvent("bot", "room", "bot", "self", "Bot", MsgContent.of("hi"), false));
        verify(client).sendGroupMsg("room", MsgContent.of("hi"));
        verify(pipeline, only()).chat(client, mention, AiSource.GROUP_CHAT);
        assertThat(usage.total("alice")).isOne();
        assertThat(history.window("g:room")).hasSize(2);
    }

    @Test
    void mentionRegistersBeforeCheckingChatAndAutomaticRepliesRespectReregistration(
            @Autowired GroupController console, @Autowired GroupSettingService settings) {
        BotClient client = mock(BotClient.class);
        String id = "chat-room";
        when(client.getGroupInfo(id)).thenReturn(new GroupInfo(id, "Chat room"));
        var first = new GroupMsgEvent("bot", id, "sender", "first", "Alice", MsgContent.of("Hi"), true);
        assertThat(new MiddlewareChain(List.of(chat)).process(client, first)).isTrue();
        verifyNoInteractions(pipeline);
        assertThat(console.list(id, 1, 10).items())
                .containsExactly(new GroupView(id, "Chat room", Access.NORMAL, false, false));

        console.update(id, new GroupUpdate(Access.NORMAL, null, true));
        var next = new GroupMsgEvent("bot", id, "sender", "next", "Alice", MsgContent.of("Hi"), true);
        when(pipeline.chat(client, next, AiSource.GROUP_CHAT)).thenReturn(true);
        assertThat(new MiddlewareChain(List.of(chat)).process(client, next)).isTrue();
        verify(pipeline).chat(client, next, AiSource.GROUP_CHAT);
        assertThat(groups.isCmdEnabled(id)).isFalse();

        settings.update(GroupSettings.builder(id).aiAutoChatEnabled(true).aiChatFrequency(1.0).build());
        console.delete(id);
        var ordinary = new GroupMsgEvent("bot", id, "sender", "auto", "Alice", MsgContent.of("Hi"), false);
        assertThat(new MiddlewareChain(List.of(chat)).process(client, ordinary)).isTrue();
        assertThat(groups.find(id)).isEqualTo(new GroupView(id, "Chat room", Access.NORMAL, false, false));
        verify(pipeline, only()).chat(client, next, AiSource.GROUP_CHAT);
    }

    @Test
    void onlyOrdinaryGroupMessagesCanTriggerAutomaticReplies(@Autowired GroupSettingService settings) {
        BotClient client = mock(BotClient.class);
        String id = "auto-room";
        when(client.getGroupInfo(id)).thenReturn(new GroupInfo(id, "Auto room"));
        groups.register(id, "Auto room");
        groups.updatePermissions(id, Access.NORMAL, null, true);
        settings.update(GroupSettings.builder(id).aiAutoChatEnabled(true).aiChatFrequency(0.0).build());
        var ordinary = new GroupMsgEvent("bot", id, "user", "msg", "Alice", MsgContent.of("Hi"), false);
        assertThat(new MiddlewareChain(List.of(chat)).process(client, ordinary)).isFalse();

        settings.update(GroupSettings.builder(id).aiChatFrequency(1.0).build());
        var self = new GroupMsgEvent("bot", id, "bot", "self", "Bot", MsgContent.of("Hi"), false);
        var command = new GroupMsgEvent("bot", id, "user", "cmd", "Alice", MsgContent.of("#Help"), false);
        assertThat(new MiddlewareChain(List.of(chat)).process(client, self)).isFalse();
        assertThat(new MiddlewareChain(List.of(chat)).process(client, command)).isFalse();
        verifyNoInteractions(pipeline);

        when(pipeline.chat(client, ordinary, AiSource.GROUP_AUTO_CHAT)).thenReturn(true);
        assertThat(new MiddlewareChain(List.of(chat)).process(client, ordinary)).isTrue();
        verify(pipeline, only()).chat(client, ordinary, AiSource.GROUP_AUTO_CHAT);
    }

    @Test
    void joinsOrdinaryMessagesAndUnknownCommandsDoNotRegisterIdentities(
            @Autowired List<Middleware> middlewares, @Autowired CmdDispatcher commands,
            @Autowired JdbcTemplate database) {
        BotClient client = mock(BotClient.class);
        var join = new GroupJoinEvent("bot", "quiet", "visitor", "admin");
        assertThat(new MiddlewareChain(middlewares).process(client, join)).isTrue();
        for (String text : List.of("hello", "#UnknownTestCommand")) {
            var event = new GroupMsgEvent("bot", "quiet", "visitor", text, "Visitor", MsgContent.of(text), false);
            assertThat(new MiddlewareChain(middlewares).process(client, event)).isFalse();
            commands.dispatch(client, event);
        }
        assertThat(groups.find("quiet")).isNull();
        assertThat(users.find("visitor")).isNull();
        assertThat(database.queryForObject(
                "SELECT COUNT(*) FROM group_setting WHERE group_id = 'quiet'", Integer.class)).isZero();
        assertThat(database.queryForObject(
                "SELECT COUNT(*) FROM user_setting WHERE user_id = 'visitor'", Integer.class)).isZero();
        verifyNoInteractions(pipeline);
    }

    @Test
    void failedChatReportsTheProviderMessageAndConsumesTheEvent() {
        assertFailureReply(BotException.external("provider detail"), "❌ Error: provider detail");
    }

    @Test
    void unexpectedFailuresAndEmptyMessagesUseTheLocalizedFallback() {
        String fallback = "❌ Something went wrong. Try again later.";
        assertFailureReply(new IllegalStateException("implementation detail"), fallback);
        assertFailureReply(BotException.internal(" "), fallback);
    }

    private void assertFailureReply(RuntimeException failure, String expected) {
        BotClient client = mock(BotClient.class);
        var event = new PrivateMsgEvent("bot", "sender", "id", "Sender", MsgContent.of("Hello"), false);
        config.update(ConfigKey.DEFAULT_LANGUAGE, "en");
        users.register("sender", "Sender");
        users.updatePermissions("sender", Access.NORMAL, null, true);
        when(pipeline.chat(client, event, AiSource.PRIVATE_CHAT)).thenThrow(failure);

        assertThat(new MiddlewareChain(List.of(chat)).process(client, event)).isTrue();
        verify(client, only()).sendPrivateMsg("sender", MsgContent.of(expected));
    }
}
