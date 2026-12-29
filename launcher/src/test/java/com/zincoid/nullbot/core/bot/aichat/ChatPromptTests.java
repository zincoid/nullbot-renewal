package com.zincoid.nullbot.core.bot.aichat;

import com.zincoid.nullbot.api.model.GroupSettings;
import com.zincoid.nullbot.api.model.UserSettings;
import com.zincoid.nullbot.api.service.GroupSettingOperations;
import com.zincoid.nullbot.api.service.UserSettingOperations;
import com.zincoid.nullbot.core.module.ai.context.TextPacket;
import com.zincoid.nullbot.core.module.config.ChatAiSettingsResolver;
import com.zincoid.nullbot.core.module.config.ConfigKey;
import com.zincoid.nullbot.core.module.config.ConfigService;
import com.zincoid.nullbot.core.platform.persistence.enums.AiSource;
import com.zincoid.nullbot.spi.event.GroupMsgEvent;
import com.zincoid.nullbot.spi.event.PrivateMsgEvent;
import com.zincoid.nullbot.spi.model.MsgContent;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
class ChatPromptTests {

    @Test
    @Transactional
    void clearedPromptsFollowTheCurrentGlobalPrompt(
            @Autowired ConfigService config, @Autowired ChatAiSettingsResolver settings,
            @Autowired GroupSettingOperations groups, @Autowired UserSettingOperations users) {
        var mention = new GroupMsgEvent("bot", "room", "sender", "msg", "Alice", MsgContent.of("Hi"), true);
        var direct = new PrivateMsgEvent("bot", "sender", "msg", "Alice", MsgContent.of("Hi"), false);
        groups.update(GroupSettings.builder("room").aiPrompt("group").build());
        users.update(UserSettings.builder("sender").privateAiPrompt("private").build());
        assertThat(settings.resolve("g:room").prompt()).isEqualTo("group");
        assertThat(settings.resolve("p:sender").prompt()).isEqualTo("private");

        groups.update(GroupSettings.builder("room").aiPrompt("").build());
        users.update(UserSettings.builder("sender").privateAiPrompt("  ").build());
        for (String value : List.of("first", "second")) {
            config.update(ConfigKey.AI_DEFAULT_PROMPT, value);
            String global = config.getString(ConfigKey.AI_DEFAULT_PROMPT);
            assertThat(ChatPrompt.context(mention, AiSource.GROUP_CHAT, settings.resolve("g:room").prompt(), global))
                    .first().isEqualTo(new TextPacket(value));
            assertThat(ChatPrompt.context(direct, AiSource.PRIVATE_CHAT, settings.resolve("p:sender").prompt(), global))
                    .first().isEqualTo(new TextPacket(value));
        }
    }
}
