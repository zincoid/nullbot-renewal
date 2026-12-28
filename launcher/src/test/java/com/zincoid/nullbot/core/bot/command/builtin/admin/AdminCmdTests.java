package com.zincoid.nullbot.core.bot.command.builtin.admin;

import com.zincoid.nullbot.api.cmd.CmdArgs;
import com.zincoid.nullbot.api.cmd.CmdContext;
import com.zincoid.nullbot.api.cmd.CmdException;
import com.zincoid.nullbot.api.exception.BotException;
import com.zincoid.nullbot.api.input.InputOperations;
import com.zincoid.nullbot.api.model.GroupSettings;
import com.zincoid.nullbot.api.model.Language;
import com.zincoid.nullbot.core.module.config.ConfigKey;
import com.zincoid.nullbot.core.module.config.ConfigService;
import com.zincoid.nullbot.core.module.config.GroupSettingService;
import com.zincoid.nullbot.core.module.i18n.LanguageService;
import com.zincoid.nullbot.core.module.i18n.Text;
import com.zincoid.nullbot.core.platform.persistence.mapper.ConfigMapper;
import com.zincoid.nullbot.core.platform.persistence.po.Config;
import com.zincoid.nullbot.spi.event.GroupMsgEvent;
import com.zincoid.nullbot.spi.model.MsgContent;
import com.zincoid.nullbot.spi.port.BotClient;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

class AdminCmdTests {

    private final CmdContext ctx = mock(CmdContext.class);
    private final GroupMsgEvent event = new GroupMsgEvent(
            "bot", "room", "user", "id", "Admin", MsgContent.of(""), false);

    @Test
    void configListLoadsOnceAndMasksSecretsWhileFallingBackToDefaults() {
        ConfigMapper mapper = mock(ConfigMapper.class);
        when(mapper.selectList(null)).thenReturn(List.of(
                Config.builder().key("cmd_prefix").value("!").build(),
                Config.builder().key("default_language").value(null).build(),
                Config.builder().key("ai_provider_api_key").value("hidden-test-value").build()));
        var command = new ConfigCmd(new ConfigService(mapper));
        var client = mock(BotClient.class);
        var context = new CmdContext(client, mock(InputOperations.class),
                event, command, List.of(), Language.EN, true);

        command.run(context, event, CmdArgs.of(List.of()));

        verify(mapper).selectList(null);
        verifyNoMoreInteractions(mapper);
        var reply = ArgumentCaptor.forClass(MsgContent.class);
        verify(client).sendGroupMsg(eq("room"), reply.capture());
        assertThat(reply.getValue().text())
                .startsWith("Config:\ncmd_prefix = !\ndefault_language = zh\nmessage_history_max_length = 64")
                .contains("ai_provider_api_url = (empty)", "ai_provider_api_key = ****")
                .doesNotContain("hidden-test-value");
    }

    @Test
    void configResolvesMixedCaseKeysAndLocalizesUnknownNames() {
        var configs = mock(ConfigService.class);
        var command = new ConfigCmd(configs);
        var context = new CmdContext(mock(BotClient.class), mock(InputOperations.class),
                event, command, List.of(), Language.ZH, true);

        command.run(context, event, CmdArgs.of(List.of("DeFaUlt_Language", "reset")));
        verify(configs).update(ConfigKey.DEFAULT_LANGUAGE, "zh");
        assertThatThrownBy(() -> command.run(context, event, CmdArgs.of(List.of("missing"))))
                .isInstanceOf(CmdException.class).hasMessage(Text.CONFIG_UNKNOWN_KEY.of(Language.ZH, "missing"));
    }

    @Test
    void configKeepsValidationWarningsButPropagatesServiceFailures() {
        ConfigService configs = mock(ConfigService.class);
        var command = new ConfigCmd(configs);
        var failure = BotException.unavailable("backend detail");
        doThrow(BotException.invalid("Expected zh or en")).when(configs).update(ConfigKey.DEFAULT_LANGUAGE, "xx");
        doThrow(failure).when(configs).update(ConfigKey.DEFAULT_LANGUAGE, "en");

        assertThatThrownBy(() -> command.run(ctx, event, CmdArgs.of(List.of("default_language", "xx"))))
                .isInstanceOfSatisfying(CmdException.class,
                        e -> assertThat(e.kind()).isEqualTo(CmdException.Kind.WARN))
                .hasMessage("Expected zh or en");
        assertThatThrownBy(() -> command.run(ctx, event, CmdArgs.of(List.of("default_language", "en"))))
                .isSameAs(failure);
    }

    @Test
    void settingRejectsAnUnrepresentableRefillInterval() {
        var command = new SettingCmd(mock(GroupSettingService.class), mock(LanguageService.class));
        var context = new CmdContext(mock(BotClient.class), mock(InputOperations.class),
                event, command, List.of(), Language.EN, true);
        CmdArgs args = CmdArgs.of(List.of("--limit", "interval", "153722868"));

        assertThatThrownBy(() -> command.run(context, event, args))
                .isInstanceOfSatisfying(CmdException.class,
                        e -> assertThat(e.kind()).isEqualTo(CmdException.Kind.WARN))
                .hasMessage("Rate limit interval must not exceed 153722867 minutes");
    }

    @Test
    void settingPropagatesStorageFailures() {
        GroupSettingService settings = mock(GroupSettingService.class);
        var command = new SettingCmd(settings, mock(LanguageService.class));
        var failure = BotException.internal("database detail");
        doThrow(failure).when(settings).update(GroupSettings.builder("room").language(Language.EN).build());

        assertThatThrownBy(() -> command.run(ctx, event, CmdArgs.of(List.of("--lang=en"))))
                .isSameAs(failure);
    }
}
