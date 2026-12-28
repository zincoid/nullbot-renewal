package com.zincoid.nullbot.core.module;

import com.zincoid.nullbot.api.model.GroupSettings;
import com.zincoid.nullbot.core.bot.aichat.tool.ReadTool;
import com.zincoid.nullbot.core.module.config.ConfigKey;
import com.zincoid.nullbot.core.module.config.ConfigService;
import com.zincoid.nullbot.core.module.config.GroupSettingService;
import com.zincoid.nullbot.core.module.content.AttachmentService;
import com.zincoid.nullbot.core.module.content.MessageService;
import com.zincoid.nullbot.core.platform.persistence.enums.MessageRole;
import com.zincoid.nullbot.core.platform.persistence.enums.MessageStatus;
import com.zincoid.nullbot.core.platform.persistence.mapper.AttachmentMapper;
import com.zincoid.nullbot.core.platform.persistence.mapper.MessageMapper;
import com.zincoid.nullbot.core.platform.persistence.po.Attachment;
import com.zincoid.nullbot.core.platform.persistence.po.Message;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class MessageHistoryTests {

    @Autowired
    private MessageService messages;
    @Autowired
    private AttachmentService attachments;
    @Autowired
    private ConfigService config;
    @Autowired
    private MessageMapper messageMapper;
    @Autowired
    private AttachmentMapper attachmentMapper;

    @Test
    void sameChatOperationsAreSerializedAndReentrant() throws Exception {
        AtomicInteger active = new AtomicInteger();
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            var attempts = IntStream.range(0, 128)
                    .mapToObj(_ -> executor.submit(() -> messages.callLocked("g:one", () -> {
                        int concurrent = active.incrementAndGet();
                        try {
                            Thread.yield();
                            return messages.callLocked("g:one", () -> concurrent);
                        } finally {
                            active.decrementAndGet();
                        }
                    })))
                    .toList();
            for (var attempt : attempts) {
                assertThat(attempt.get(5, TimeUnit.SECONDS)).isOne();
            }
        }
    }

    @Test
    void attachmentLookupsPreserveIdOrderAndMessageScope() {
        messages.record(message("a", "g:one"));
        messages.record(message("b", "g:one"));
        attach("a");
        attach("b");
        attachmentMapper.insert(Attachment.builder().messageId("a").userId("u")
                .original("next.png").stored("next.png").size(17L).createdAt(LocalDateTime.now()).build());

        var rows = attachments.listByMessageId("a");
        Long first = rows.getFirst().getId();
        Long last = rows.getLast().getId();
        assertThat(first).isLessThan(last);
        assertThat(attachments.idsByMessageId("a")).containsExactly(first, last);
        assertThat(attachments.urisByMessageId("a")).extracting(uri -> uri.substring(uri.lastIndexOf('/') + 1))
                .containsExactly("test-a.png", "next.png");
        assertThat(attachments.urisByMessageId("absent")).isEmpty();

        var tool = new ReadTool(messages, attachments);
        assertThat(tool.run(null, "{\"id\":\"a\"}").text())
                .isEqualTo("[id=a] User(u): Message a\nAttachments: " + first + ", " + last);
    }

    @Test
    void trimsOnlyOverflowAndDeletesItsAttachments() {
        config.update(ConfigKey.MESSAGE_HISTORY_MAX_LENGTH, "2");
        messages.record(message("a", "g:one"));
        messages.record(message("b", "g:one"));
        messages.record(message("other", "p:one"));
        attach("a");
        attach("b");
        messages.markRead(List.of("a"));

        messages.record(message("c", "g:one"));

        assertThat(messages.window("g:one")).extracting(Message::getId).containsExactly("b", "c");
        assertThat(messages.find("a")).isNull();
        assertThat(attachments.listByMessageId("a")).isEmpty();
        assertThat(attachments.listByMessageId("b")).hasSize(1);
        assertThat(messages.clear("g:one")).isEqualTo(2);
        assertThat(messages.clear("g:one")).isZero();
        assertThat(attachments.listByMessageId("b")).isEmpty();
        assertThat(messages.window("p:one")).extracting(Message::getId).containsExactly("other");
    }

    @Test
    void handlesTiedTimestampsAndBacklogsLargerThanOneDeleteBatch() {
        config.update(ConfigKey.MESSAGE_HISTORY_MAX_LENGTH, "3");
        LocalDateTime time = LocalDateTime.of(2020, 1, 1, 0, 0);
        for (int i = 0; i < 300; i++) {
            Message old = message("m%03d".formatted(i), "g:backlog");
            old.setCreatedAt(time);
            messageMapper.insert(old);
        }
        attach("m000");
        attach("m297");
        attach("m298");
        assertThat(messages.window("g:backlog")).extracting(Message::getId)
                .containsExactly("m297", "m298", "m299");

        messages.record(message("latest", "g:backlog"));

        assertThat(messages.getUncompacted("g:backlog")).extracting(Message::getId)
                .containsExactly("m298", "m299", "latest");
        assertThat(attachments.listByMessageId("m000")).isEmpty();
        assertThat(attachments.listByMessageId("m297")).isEmpty();
        assertThat(attachments.listByMessageId("m298")).hasSize(1);
    }

    @Test
    void withMemoryEnabledTrimmingStopsAtTheOldestReadMessage(@Autowired GroupSettingService settings) {
        String chat = "g:protected";
        settings.update(GroupSettings.builder("protected").aiEpisodicMemoryEnabled(true).build());
        for (String id : List.of("a", "b", "c")) {
            messages.record(message(id, chat));
        }
        messages.markRead(List.of("b"));
        config.update(ConfigKey.MESSAGE_HISTORY_MAX_LENGTH, "1");

        messages.record(message("d", chat));

        assertThat(messages.getUncompacted(chat)).extracting(Message::getId).containsExactly("b", "c", "d");
        assertThat(messages.window(chat)).extracting(Message::getId).containsExactly("d");
    }

    @Test
    void messageStatusMovesOnlyForward() {
        messages.record(message("a", "g:one"));
        messages.record(message("b", "g:one"));
        messages.markRead(List.of("a", "a"));
        messages.markCompacted(List.of("a", "b"));
        messages.markRead(List.of("a", "b"));

        assertThat(messages.find("a").getStatus()).isEqualTo(MessageStatus.COMPACTED);
        assertThat(messages.getRead("g:one")).extracting(Message::getId).containsExactly("b");
        assertThat(messages.getUncompacted("g:one")).extracting(Message::getId).containsExactly("b");
    }

    private void attach(String messageId) {
        attachmentMapper.insert(Attachment.builder().messageId(messageId).userId("u")
                .original("image.png").stored("test-" + messageId + ".png")
                .size(42L).createdAt(LocalDateTime.now()).build());
    }

    private static Message message(String id, String chatId) {
        return Message.builder().id(id).chatId(chatId).userId("u").nickname("User")
                .role(MessageRole.USER).content("Message " + id).build();
    }
}
