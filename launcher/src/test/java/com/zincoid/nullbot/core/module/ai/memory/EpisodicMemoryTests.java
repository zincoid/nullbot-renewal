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

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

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
        recordMessages();
    }

    @Test
    void storesSummaryAndMarksOnlyTheOldestHalf() {
        compact(() -> {});

        var first = memories.getEpisodic(CHAT);
        assertThat(first.getContent()).isEqualTo("summary");
        assertThat(first.getCreatedAt()).isEqualTo(first.getUpdatedAt());
        assertThat(messages.getRead(CHAT)).extracting(Message::getExternalId).containsExactly("m3", "m4");

        compact(() -> {}, "new summary");
        var latest = memories.getEpisodic(CHAT);
        assertThat(latest.getId()).isEqualTo(first.getId());
        assertThat(latest.getCreatedAt()).isEqualTo(first.getCreatedAt());
        assertThat(latest.getContent()).isEqualTo("new summary");
        assertThat(messages.getRead(CHAT)).extracting(Message::getExternalId).containsExactly("m4");
    }

    @Test
    void summaryTruncationPreservesWholeCharacters() {
        String prefix = "x".repeat(1023);
        compact(() -> {}, prefix + "🌿");
        assertThat(memories.getEpisodic(CHAT).getContent()).isEqualTo(prefix);

        String exact = "x".repeat(1022) + "🌿";
        compact(() -> {}, exact);
        assertThat(memories.getEpisodic(CHAT).getContent()).isEqualTo(exact);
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
    void clearingAndReusingPlatformIdsCannotReviveTheOldBatch() {
        long calls = usage.total().count();
        compact(() -> {
            messages.clear(CHAT);
            recordMessages();
        });
        assertThat(memories.getEpisodic(CHAT)).isNull();
        assertThat(messages.getRead(CHAT)).hasSize(4);
        assertThat(usage.total().count()).isEqualTo(calls + 1);
    }

    @Test
    void anotherWriterCanCreateOrReplaceTheSummaryWhileTheModelRuns() {
        compact(() -> memories.saveEpisodic(CHAT, null, "winner"));
        var first = memories.getEpisodic(CHAT);
        assertThat(first.getContent()).isEqualTo("winner");
        compact(() -> {
            memories.clearEpisodic(CHAT);
            memories.saveEpisodic(CHAT, null, "winner");
        });
        var replacement = memories.getEpisodic(CHAT);
        assertThat(replacement.getId()).isNotEqualTo(first.getId());
        assertThat(replacement.getContent()).isEqualTo("winner");
        assertThat(messages.getRead(CHAT)).hasSize(4);
    }

    @Test
    void doesNotRestoreASummaryClearedDuringGeneration() {
        memories.saveEpisodic(CHAT, null, "old");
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

    private void recordMessages() {
        for (String id : List.of("m1", "m2", "m3", "m4")) {
            messages.record(Message.builder()
                    .chatType(ChatType.GROUP).targetId("summary").externalId(id).senderId("u").senderName("user")
                    .role(MessageRole.USER).content("Message " + id).build());
        }
        messages.markRead(messages.window(CHAT).stream().map(Message::getId).toList());
    }

    private void enable(boolean enabled) {
        settings.update(GroupSettings.builder("summary").aiEpisodicMemoryEnabled(enabled).build());
    }

    private void compact(Runnable whileGenerating) {
        compact(whileGenerating, "summary");
    }

    private void compact(Runnable whileGenerating, String output) {
        Model model = request -> {
            whileGenerating.run();
            return ModelResponse.text(output, null, null);
        };
        new EpisodicMemory(model, store, usage, config).compact(CHAT);
    }
}
