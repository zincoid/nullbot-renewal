package com.zincoid.nullbot.core.bot.middleware;

import com.zincoid.nullbot.api.exception.BotException;
import com.zincoid.nullbot.api.model.Language;
import com.zincoid.nullbot.core.bot.account.EventIdentityRegistrar;
import com.zincoid.nullbot.core.bot.aichat.ChatPipeline;
import com.zincoid.nullbot.core.bot.command.CmdParser;
import com.zincoid.nullbot.core.module.config.GroupSettingService;
import com.zincoid.nullbot.core.module.i18n.LanguageService;
import com.zincoid.nullbot.core.module.identity.GroupService;
import com.zincoid.nullbot.core.module.identity.UserService;
import com.zincoid.nullbot.core.module.rule.GroupRateLimiter;
import com.zincoid.nullbot.core.platform.persistence.enums.AiSource;
import com.zincoid.nullbot.spi.event.PrivateMsgEvent;
import com.zincoid.nullbot.spi.model.MsgContent;
import com.zincoid.nullbot.spi.port.BotClient;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.only;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ChatMiddlewareTests {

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
        ChatPipeline pipeline = mock(ChatPipeline.class);
        LanguageService languages = mock(LanguageService.class);
        UserService users = mock(UserService.class);
        var event = new PrivateMsgEvent("bot", "sender", "id", "Sender", MsgContent.of("Hello"), false);
        when(languages.defaultLanguage()).thenReturn(Language.EN);
        when(users.isPrivateAiChatEnabled("sender")).thenReturn(true);
        when(pipeline.chat(client, event, AiSource.PRIVATE_CHAT)).thenThrow(failure);
        var chat = new ChatMiddleware(
                pipeline, mock(CmdParser.class), mock(GroupSettingService.class), languages,
                mock(EventIdentityRegistrar.class), mock(GroupService.class), users, mock(GroupRateLimiter.class));

        assertThat(new MiddlewareChain(List.of(chat)).process(client, event)).isTrue();
        verify(client, only()).sendPrivateMsg("sender", MsgContent.of(expected));
    }
}
