package com.zincoid.nullbot.core.bot.command.builtin.admin;

import com.zincoid.nullbot.api.cmd.CmdArgs;
import com.zincoid.nullbot.api.cmd.CmdContext;
import com.zincoid.nullbot.api.cmd.CmdException;
import com.zincoid.nullbot.api.exception.BotException;
import com.zincoid.nullbot.api.model.GroupSettings;
import com.zincoid.nullbot.api.model.Language;
import com.zincoid.nullbot.core.module.config.ConfigKey;
import com.zincoid.nullbot.core.module.config.ConfigService;
import com.zincoid.nullbot.core.module.config.GroupSettingService;
import com.zincoid.nullbot.core.module.i18n.LanguageService;
import com.zincoid.nullbot.spi.event.GroupMsgEvent;
import com.zincoid.nullbot.spi.model.MsgContent;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;

class AdminCmdTests {

    private final CmdContext ctx = mock(CmdContext.class);
    private final GroupMsgEvent event = new GroupMsgEvent(
            "bot", "room", "user", "id", "Admin", MsgContent.of(""), false);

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
    void settingPropagatesStorageFailures() {
        GroupSettingService settings = mock(GroupSettingService.class);
        var command = new SettingCmd(settings, mock(LanguageService.class));
        var failure = BotException.internal("database detail");
        doThrow(failure).when(settings).update(GroupSettings.builder("room").language(Language.EN).build());

        assertThatThrownBy(() -> command.run(ctx, event, CmdArgs.of(List.of("--lang=en"))))
                .isSameAs(failure);
    }
}
