package com.zincoid.nullbot.core.module.ai.memory;

import com.zincoid.nullbot.core.module.ai.model.Model;
import com.zincoid.nullbot.core.module.ai.model.ModelRes;
import com.zincoid.nullbot.core.module.config.ConfigService;
import com.zincoid.nullbot.core.module.memory.MemoryService;
import com.zincoid.nullbot.core.module.message.MessageService;
import com.zincoid.nullbot.core.module.setting.GroupSettingService;
import com.zincoid.nullbot.core.module.usage.AiUsageService;
import com.zincoid.nullbot.core.platform.persistence.enums.MessageRole;
import com.zincoid.nullbot.core.platform.persistence.po.GroupSetting;
import com.zincoid.nullbot.core.platform.persistence.po.Message;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class RollingSummaryMemoryTests {

    private static final String CHAT = "g:summary";

    @Autowired
    private EpisodicCompactionStore store;
    @Autowired
    private MessageService messages;
    @Autowired
    private MemoryService memories;
    @Autowired
    private GroupSettingService settings;
    @Autowired
    private ConfigService config;
    @Autowired
    private AiUsageService usage;

    @BeforeEach
    void prepare() {
        enable(true);
        List<String> ids = List.of("m1", "m2", "m3", "m4");
        for (String id : ids) {
            messages.record(Message.builder()
                    .id(id).chatId(CHAT).userId("u").nickname("user")
                    .role(MessageRole.USER).content("Message " + id).build());
        }
        messages.markRead(ids);
    }

    @Test
    void storesSummaryAndMarksOnlyTheOldestHalf() {
        compact(() -> {});

        assertThat(memories.getEpisodic(CHAT).getContent()).isEqualTo("summary");
        assertThat(messages.getRead(CHAT)).extracting(Message::getId).containsExactly("m3", "m4");
    }

    @Test
    void discardsReplyIfOneOfTheClaimedMessagesWasDeleted() {
        compact(() -> messages.remove(List.of("m1")));

        assertThat(memories.getEpisodic(CHAT)).isNull();
        assertThat(messages.getRead(CHAT)).hasSize(3);
    }

    @Test
    void doesNotRestoreASummaryClearedDuringGeneration() {
        memories.putEpisodic(CHAT, "old");
        compact(() -> memories.clearEpisodic(CHAT));

        assertThat(memories.getEpisodic(CHAT)).isNull();
        assertThat(messages.getRead(CHAT)).hasSize(4);
    }

    @Test
    void disablingMemoryWhileTheModelIsRunningCancelsTheWrite() {
        compact(() -> enable(false));

        assertThat(memories.getEpisodic(CHAT)).isNull();
        assertThat(messages.getRead(CHAT)).hasSize(4);
    }

    private void enable(boolean enabled) {
        settings.update(GroupSetting.builder().groupId("summary").aiEpisodicMemoryEnabled(enabled).build());
    }

    private void compact(Runnable whileGenerating) {
        Model model = request -> {
            whileGenerating.run();
            return ModelRes.text("summary", null, null);
        };
        new RollingSummaryMemory(model, store, usage, config).compact(CHAT);
    }
}
