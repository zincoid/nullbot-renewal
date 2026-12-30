package com.zincoid.nullbot.core.module;

import com.zincoid.nullbot.api.ai.tool.ToolHost;
import com.zincoid.nullbot.api.exception.BotException;
import com.zincoid.nullbot.api.model.GroupSettings;
import com.zincoid.nullbot.core.bot.aichat.tool.ReadTool;
import com.zincoid.nullbot.core.bot.aichat.tool.ViewTool;
import com.zincoid.nullbot.core.module.config.ConfigKey;
import com.zincoid.nullbot.core.module.config.ConfigService;
import com.zincoid.nullbot.core.module.config.GroupSettingService;
import com.zincoid.nullbot.core.module.content.AttachmentService;
import com.zincoid.nullbot.core.module.content.MessageService;
import com.zincoid.nullbot.core.module.identity.ChatIds;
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
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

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
    void differentChatsMayReuseTheSamePlatformMessageId() {
        long group = record("9", "g:123");
        assertThat(messages.canRecall("g:123", "9")).isTrue();
        assertThat(messages.canRecall("p:123", "9")).isFalse();
        long user = record("9", "p:123");
        assertThat(messages.canRecall("g:123", "9")).isFalse();
        assertThat(group).isNotEqualTo(user);
        assertThat(messages.find("p:123", "9").getId()).isEqualTo(user);
        assertThat(messages.findRecord("p:123", group)).isNull();
        assertThat(messages.chats()).extracting(MessageService.ChatSummary::chatId).contains("g:123", "p:123");
        messages.markRead(List.of(group));
        assertThat(messages.getRead("p:123")).isEmpty();
        assertThat(messages.clear("g:123")).isOne();
        assertThat(messages.window("p:123")).extracting(Message::getId).containsExactly(user);
        assertThat(record("9", "g:123")).isNotEqualTo(group);
    }

    @Test
    void validatesPlatformIdsAndSenderNamesBeforeWriting() {
        String max = "x".repeat(64);
        String chat = "p:" + max;
        var valid = message(max, chat);
        valid.setSenderId(max);
        valid.setSenderName("名".repeat(256));
        messages.record(valid);
        assertThat(messages.find(chat, max)).isEqualTo(valid);

        var invalid = message("other", chat);
        invalid.setSenderName("名".repeat(257));
        assertThatThrownBy(() -> messages.record(invalid)).isInstanceOf(BotException.class);
        invalid.setSenderName("");
        invalid.setSenderId(max + "x");
        assertThatThrownBy(() -> messages.record(invalid)).isInstanceOf(BotException.class);
        assertThatThrownBy(() -> messages.record(message(max + "x", chat))).isInstanceOf(BotException.class);
        assertThatThrownBy(() -> messages.record(message("other", chat + "x"))).isInstanceOf(BotException.class);
        assertThat(messages.window(chat)).hasSize(1);
    }

    @Test
    void onlyMatchingRedeliveriesAreIgnored() {
        String chat = "g:duplicates";
        long id = record("1", chat);
        assertThat(messages.record(message("1", chat))).isFalse();
        var changed = message("1", chat);
        changed.setContent("different");
        assertThatThrownBy(() -> messages.record(changed))
                .isInstanceOf(BotException.class).hasMessageContaining("conflict");
        changed.setContent("Message 1");
        changed.setSenderId("other");
        assertThatThrownBy(() -> messages.record(changed)).isInstanceOf(BotException.class);
        assertThat(messages.findRecord(chat, id).getContent()).isEqualTo("Message 1");
    }

    @Test
    void attachmentLookupsPreserveIdOrderAndMessageScope(@Autowired ViewTool view) {
        long a = record("a", "g:one");
        long b = record("b", "g:one");
        attach(a, "test-a.png");
        attach(b, "test-b.png");
        attach(a, "next.png");

        var rows = attachments.listByMessageId(a);
        Long first = rows.getFirst().getId();
        Long last = rows.getLast().getId();
        assertThat(first).isLessThan(last);
        assertThat(attachments.idsByMessageId(a)).containsExactly(first, last);
        assertThat(attachments.urisByMessageId(a)).extracting(uri -> uri.substring(uri.lastIndexOf('/') + 1))
                .containsExactly("test-a.png", "next.png");
        assertThat(attachments.urisByMessageId(-1L)).isEmpty();

        ToolHost host = mock(ToolHost.class);
        when(host.chatId()).thenReturn("g:one", "p:one");
        var tool = new ReadTool(messages, attachments);
        String query = "{\"id\":\"a\"}";
        assertThat(tool.run(host, query).text())
                .isEqualTo("[id=a] User(u): Message a\nAttachments: " + first + ", " + last);
        assertThat(tool.run(host, query).error()).isTrue();
        assertThat(view.run(host, "{\"attachment\":" + first + "}").text()).contains("Attachment not found");
    }

    @Test
    void trimsOnlyOverflowAndDeletesItsAttachments() {
        config.update(ConfigKey.MESSAGE_HISTORY_MAX_LENGTH, "2");
        long a = record("a", "g:one");
        long b = record("b", "g:one");
        record("other", "p:one");
        attach(a, "test-a.png");
        attach(b, "test-b.png");
        messages.markRead(List.of(a));

        messages.record(message("c", "g:one"));

        assertThat(messages.window("g:one")).extracting(Message::getExternalId).containsExactly("b", "c");
        assertThat(messages.find("g:one", "a")).isNull();
        assertThat(attachments.listByMessageId(a)).isEmpty();
        assertThat(attachments.listByMessageId(b)).hasSize(1);
        assertThat(messages.clear("g:one")).isEqualTo(2);
        assertThat(messages.clear("g:one")).isZero();
        assertThat(attachments.listByMessageId(b)).isEmpty();
        assertThat(messages.window("p:one")).extracting(Message::getExternalId).containsExactly("other");
    }

    @Test
    void handlesTiedTimestampsAndBacklogsLargerThanOneDeleteBatch() {
        config.update(ConfigKey.MESSAGE_HISTORY_MAX_LENGTH, "3");
        LocalDateTime time = LocalDateTime.of(2020, 1, 1, 0, 0);
        long[] ids = new long[300];
        for (int i = 0; i < ids.length; i++) {
            Message old = message("m" + i, "g:backlog");
            old.setCreatedAt(time);
            messageMapper.insert(old);
            ids[i] = old.getId();
        }
        attach(ids[0], "first.png");
        attach(ids[297], "old.png");
        attach(ids[298], "retained.png");
        assertThat(messages.window("g:backlog")).extracting(Message::getExternalId)
                .containsExactly("m297", "m298", "m299");

        messages.record(message("latest", "g:backlog"));

        assertThat(messages.getUncompacted("g:backlog")).extracting(Message::getExternalId)
                .containsExactly("m298", "m299", "latest");
        assertThat(attachments.listByMessageId(ids[0])).isEmpty();
        assertThat(attachments.listByMessageId(ids[297])).isEmpty();
        assertThat(attachments.listByMessageId(ids[298])).hasSize(1);
    }

    @Test
    void withMemoryEnabledTrimmingStopsAtTheOldestReadMessage(@Autowired GroupSettingService settings) {
        String chat = "g:protected";
        settings.update(GroupSettings.builder("protected").aiEpisodicMemoryEnabled(true).build());
        for (String id : List.of("a", "b", "c")) {
            messages.record(message(id, chat));
        }
        messages.markRead(List.of(messages.find(chat, "b").getId()));
        config.update(ConfigKey.MESSAGE_HISTORY_MAX_LENGTH, "1");

        messages.record(message("d", chat));

        assertThat(messages.getUncompacted(chat)).extracting(Message::getExternalId).containsExactly("b", "c", "d");
        assertThat(messages.window(chat)).extracting(Message::getExternalId).containsExactly("d");
    }

    @Test
    void messageStatusMovesOnlyForward() {
        long a = record("a", "g:one");
        long b = record("b", "g:one");
        messages.markRead(List.of(a, a));
        messages.markCompacted(List.of(a, b));
        messages.markRead(List.of(a, b));

        assertThat(messages.find("g:one", "a").getStatus()).isEqualTo(MessageStatus.COMPACTED);
        assertThat(messages.getRead("g:one")).extracting(Message::getId).containsExactly(b);
        assertThat(messages.getUncompacted("g:one")).extracting(Message::getId).containsExactly(b);
    }

    private long record(String id, String chatId) {
        Message row = message(id, chatId);
        messages.record(row);
        return row.getId();
    }

    private void attach(long recordId, String stored) {
        attachmentMapper.insert(Attachment.builder().messageId(recordId)
                .original("image.png").stored(stored)
                .size(42L).createdAt(LocalDateTime.now()).build());
    }

    private static Message message(String id, String chatId) {
        return Message.builder().chatType(ChatIds.type(chatId)).targetId(ChatIds.rawId(chatId))
                .externalId(id).senderId("u").senderName("User")
                .role(MessageRole.USER).content("Message " + id).build();
    }
}
