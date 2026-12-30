package com.zincoid.nullbot.core.module.ai.memory;

import com.zincoid.nullbot.api.ai.model.Model;
import com.zincoid.nullbot.api.ai.model.ModelResponse;
import com.zincoid.nullbot.api.model.GroupSettings;
import com.zincoid.nullbot.core.module.config.ConfigService;
import com.zincoid.nullbot.core.module.config.GroupSettingService;
import com.zincoid.nullbot.core.module.content.MessageService;
import com.zincoid.nullbot.core.module.usage.AiUsageService;
import com.zincoid.nullbot.core.platform.persistence.enums.ChatType;
import com.zincoid.nullbot.core.platform.persistence.enums.MessageRole;
import com.zincoid.nullbot.core.platform.persistence.po.Message;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class EpisodicMemoryTests {

    private static final String CHAT = "g:summary";

    @Autowired
    private CompactionStore store;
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
        for (String id : List.of("m1", "m2", "m3", "m4")) {
            messages.record(Message.builder()
                    .chatType(ChatType.GROUP).targetId("summary").externalId(id).senderId("u").senderName("user")
                    .role(MessageRole.USER).content("Message " + id).build());
        }
        messages.markRead(messages.window(CHAT).stream().map(Message::getId).toList());
    }

    @Test
    void storesSummaryAndMarksOnlyTheOldestHalf() {
        compact(() -> {});

        assertThat(memories.getEpisodic(CHAT).getContent()).isEqualTo("summary");
        assertThat(messages.getRead(CHAT)).extracting(Message::getExternalId).containsExactly("m3", "m4");
    }

    @Test
    void discardsReplyIfOneOfTheSourceMessagesWasDeleted() {
        compact(() -> messages.remove(List.of(messages.find(CHAT, "m1").getId())));

        assertThat(memories.getEpisodic(CHAT)).isNull();
        assertThat(messages.getRead(CHAT)).hasSize(3);
    }

    @Test
    void clearingHistoryDuringGenerationDiscardsTheSummary() {
        compact(() -> messages.clear(CHAT));

        assertThat(memories.getEpisodic(CHAT)).isNull();
        assertThat(messages.window(CHAT)).isEmpty();
    }

    @Test
    void otherThreadsCanAcquireTheChatLockWhileTheModelRuns() {
        compact(() -> assertTimeoutPreemptively(Duration.ofSeconds(3),
                () -> messages.callLocked(CHAT, () -> true)));

        assertThat(memories.getEpisodic(CHAT).getContent()).isEqualTo("summary");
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
        settings.update(GroupSettings.builder("summary").aiEpisodicMemoryEnabled(enabled).build());
    }

    private void compact(Runnable whileGenerating) {
        Model model = request -> {
            whileGenerating.run();
            return ModelResponse.text("summary", null, null);
        };
        new EpisodicMemory(model, store, usage, config).compact(CHAT);
    }
}
