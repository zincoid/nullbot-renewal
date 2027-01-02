package com.zincoid.nullbot.core.module.ai.memory;

import com.zincoid.nullbot.api.ai.message.AiMsg;
import com.zincoid.nullbot.api.ai.model.Model;
import com.zincoid.nullbot.api.ai.model.ModelResponse;
import com.zincoid.nullbot.api.ai.tool.ToolHost;
import com.zincoid.nullbot.api.exception.BotException;
import com.zincoid.nullbot.core.bot.aichat.tool.MemoryTool;
import com.zincoid.nullbot.core.module.ai.context.TextPacket;
import com.zincoid.nullbot.core.module.config.ChatAiSettingsResolver;
import com.zincoid.nullbot.core.module.config.ConfigService;
import com.zincoid.nullbot.core.module.content.MessageService;
import com.zincoid.nullbot.core.module.usage.AiUsageService;
import com.zincoid.nullbot.core.platform.persistence.DbProperties;
import com.zincoid.nullbot.core.platform.persistence.enums.ChatType;
import com.zincoid.nullbot.core.platform.persistence.enums.MessageRole;
import com.zincoid.nullbot.core.platform.persistence.po.Message;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.mockito.AdditionalAnswers.delegatesTo;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class MemoryIntegrationTests {

    private static final String CHAT = "g:notes";

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void compactionReleasesTheConnectionAndRollsBackAPartialWrite(
            @Autowired MessageService messages, @Autowired MemoryService memories,
            @Autowired TransactionTemplate transactions, @Autowired ConfigService config) {
        var source = Message.builder().chatType(ChatType.GROUP).targetId("notes").externalId("batch")
                .senderId("u").senderName("User").role(MessageRole.USER).content("hello").build();
        messages.record(source);
        try {
            messages.markRead(List.of(source.getId()));
            var settings = mock(ChatAiSettingsResolver.class);
            when(settings.resolve(CHAT)).thenReturn(new ChatAiSettingsResolver.Profile(null, null, false, true, true));
            var partial = mock(MessageService.class, delegatesTo(messages));
            doReturn(0).when(partial).markCompacted(anyCollection());
            var store = new CompactionStore(partial, memories, settings, transactions);
            Model model = _ -> {
                // Other threads need the lock and the only SQLite connection during inference
                assertTimeoutPreemptively(Duration.ofSeconds(3), () ->
                        assertThat(messages.callLocked(CHAT, () -> messages.getRead(CHAT))).hasSize(1));
                return ModelResponse.text("pending", null, null);
            };
            new EpisodicMemory(model, store, mock(AiUsageService.class), config).compact(CHAT);
            verify(partial).markCompacted(List.of(source.getId()));
            assertThat(memories.getEpisodic(CHAT)).isNull();
            assertThat(messages.getRead(CHAT)).hasSize(1);
        } finally {
            messages.clear(CHAT);
            memories.clearEpisodic(CHAT);
        }
    }

    @Test
    void workingMemoryLabelsUsersAndKeepsAssistantReasoning(
            @Autowired WorkingMemory working, @Autowired MessageService messages) {
        messages.record(Message.builder()
                .chatType(ChatType.GROUP).targetId("notes").externalId("msg1").senderId("u").senderName("Alice")
                .role(MessageRole.USER).content("hello").build());
        messages.record(Message.builder()
                .chatType(ChatType.GROUP).targetId("notes").externalId("msg2").senderId("bot").senderName("Bot")
                .role(MessageRole.ASSISTANT).content("hi").reasoning("greet").build());

        assertThat(working.read(CHAT)).containsExactly(
                AiMsg.user("[id=msg1] Alice(u): hello"), AiMsg.assistant("hi").withReasoning("greet"));
        assertThat(messages.getRead(CHAT)).hasSize(2);
        assertThat(messages.markCompacted(List.of(messages.find(CHAT, "msg1").getId()))).isOne();
        assertThat(working.read(CHAT)).containsExactly(AiMsg.assistant("hi").withReasoning("greet"));
    }

    @Test
    void historyAndMemoriesCanBeClearedIndependently(
            @Autowired MessageService messages, @Autowired MemoryService memories) {
        var message = Message.builder().chatType(ChatType.GROUP).targetId("notes")
                .senderId("u").senderName("Alice").role(MessageRole.USER).content("hello");
        messages.record(message.externalId("first").build());
        assertThat(memories.saveEpisodic(CHAT, null, "summary")).isTrue();
        var fact = memories.addSemantic(CHAT, "likes tea");

        assertThat(messages.clear(CHAT)).isOne();
        assertThat(memories.getEpisodic(CHAT).getContent()).isEqualTo("summary");
        assertThat(memories.listSemantic(CHAT)).containsExactly(fact);

        messages.record(message.externalId("next").build());
        memories.clearSemantic(CHAT);
        memories.clearEpisodic(CHAT);
        assertThat(messages.window(CHAT)).extracting(Message::getExternalId).containsExactly("next");
    }

    @Test
    void correctionsKeepTheIdAndReachTheNextContext(
            @Autowired MemoryTool tool, @Autowired MemoryService memories, @Autowired SemanticMemory semantic) {
        ToolHost host = mock(ToolHost.class);
        when(host.chatId()).thenReturn(CHAT);
        var note = memories.addSemantic(CHAT, "likes tea");
        var reply = tool.run(host, """
                {"action":"update","id":%d,"content":"  likes   coffee  "}""".formatted(note.getId()));
        assertThat(reply.error()).isFalse();
        assertThat(semantic.context(CHAT)).containsExactly(
                new TextPacket("[Semantic memory]\n- id=" + note.getId() + ": likes coffee"));
        var updated = memories.listSemantic(CHAT).getFirst();
        assertThat(updated.getCreatedAt()).isEqualTo(note.getCreatedAt());
        assertThat(memories.addSemantic(CHAT, "likes coffee")).isEqualTo(updated);
    }

    @Test
    void duplicateFactsFollowTheDatabaseCollation(@Autowired MemoryService memories, @Autowired DbProperties db) {
        var first = memories.addSemantic(CHAT, "Tea");
        var second = memories.addSemantic(CHAT, "tea");
        if (db.getType() == DbProperties.DbType.SQLITE) {
            assertThat(second.getId()).isNotEqualTo(first.getId());
        } else {
            assertThat(second).isEqualTo(first);
        }
    }

    @Test
    void editsValidateContentAndNeverMoveOrMergeFacts(@Autowired MemoryService memories) {
        String prefix = "x".repeat(511);
        var first = memories.addSemantic(CHAT, prefix + "a");
        var second = memories.addSemantic(CHAT, prefix + "b");
        assertThat(first.getId()).isNotEqualTo(second.getId());
        assertThat(memories.updateSemantic("p:notes", first.getId(), "private")).isFalse();
        assertThat(memories.updateSemantic("g:other", first.getId(), "group")).isFalse();
        assertThat(memories.updateSemantic(CHAT, first.getId(), " " + first.getContent())).isTrue();
        assertThat(memories.addSemantic(CHAT, first.getContent())).isEqualTo(first);

        String exact = "🌿".repeat(256);
        assertThat(memories.updateSemantic(CHAT, first.getId(), exact)).isTrue();
        var edited = memories.addSemantic(CHAT, exact);
        assertThat(edited.getId()).isEqualTo(first.getId());
        for (String invalid : List.of(" \n ", exact + "x")) {
            assertThatThrownBy(() -> memories.addSemantic(CHAT, invalid)).isInstanceOf(BotException.class);
            assertThatThrownBy(() -> memories.updateSemantic(CHAT, first.getId(), invalid))
                    .isInstanceOf(BotException.class);
        }
        assertThatThrownBy(() -> memories.updateSemantic(CHAT, first.getId(), second.getContent()))
                .isInstanceOfSatisfying(BotException.class,
                        error -> assertThat(error.kind()).isEqualTo(BotException.Kind.CONFLICT));
        assertThat(memories.listSemantic(CHAT)).containsExactlyInAnyOrder(edited, second);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void concurrentAddsReturnTheOriginalFact(
            @Autowired MemoryService memories, @Autowired DbProperties db,
            @Autowired TransactionTemplate transactions) throws Exception {
        var start = new CyclicBarrier(2);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var first = pool.submit(() -> {
                start.await(5, TimeUnit.SECONDS);
                return memories.addSemantic(CHAT, "喜欢喝茶");
            });
            var second = pool.submit(() -> {
                start.await(5, TimeUnit.SECONDS);
                return memories.addSemantic(CHAT, " 喜欢喝茶 ");
            });
            assertThat(first.get()).isEqualTo(second.get());
            assertThat(memories.listSemantic(CHAT)).containsExactly(first.get());

            if (db.getType() == DbProperties.DbType.MYSQL) {
                // After a conflict, the query must see the row missing from its snapshot
                transactions.executeWithoutResult(_ -> {
                    assertThat(memories.searchSemantic(CHAT, "周五有空", 1)).isEmpty();
                    var winner = CompletableFuture.supplyAsync(() -> memories.addSemantic(CHAT, "周五有空"), pool)
                            .orTimeout(10, TimeUnit.SECONDS).join();
                    assertThat(memories.addSemantic(CHAT, " 周五有空 ")).isEqualTo(winner);
                });
            }
        } finally {
            memories.clearSemantic(CHAT);
        }
    }

    @Test
    void editedFactsSortFirstAndCountsIncludeHiddenRows(
            @Autowired MemoryService memories, @Autowired SemanticMemory semantic,
            @Autowired MemoryTool tool, @Autowired JdbcTemplate database) {
        var time = LocalDateTime.of(2025, 1, 1, 0, 0);
        database.batchUpdate("""
                INSERT INTO semantic_memory (chat_type, target_id, content, created_at, updated_at)
                VALUES (0, 'notes', ?, ?, ?)
                """, IntStream.rangeClosed(1, 501).mapToObj(i -> new Object[]{"fact " + i, time, time}).toList());
        assertThat(memories.saveEpisodic(CHAT, null, "summary")).isTrue();
        var oldest = memories.addSemantic(CHAT, "fact 1");
        assertThat(memories.listSemantic(CHAT)).hasSize(500).doesNotContain(oldest);
        assertThat(memories.updateSemantic(CHAT, oldest.getId(), "fact corrected")).isTrue();
        var recent = memories.searchSemantic(CHAT, "fact", 100);
        assertThat(recent).hasSize(64);
        assertThat(recent.getFirst().getId()).isEqualTo(oldest.getId());
        assertThat(recent.get(1).getContent()).isEqualTo("fact 501");
        assertThat(memories.chats()).contains(new MemoryService.ChatSummary(
                CHAT, 1, 501, recent.getFirst().getUpdatedAt()));

        ToolHost host = mock(ToolHost.class);
        when(host.chatId()).thenReturn(CHAT);
        var search = tool.run(host, """
                {"action":"search"}""");
        assertThat(search.text().lines().toList()).hasSize(16);
        var packet = (TextPacket) semantic.context(CHAT).getFirst();
        assertThat(packet.text().lines().toList()).hasSize(17);
        assertThat(packet.text()).contains("fact corrected");
        memories.clearEpisodic(CHAT);
        assertThat(memories.chats()).contains(new MemoryService.ChatSummary(
                CHAT, 0, 501, recent.getFirst().getUpdatedAt()));
        memories.clearSemantic(CHAT);
        assertThat(memories.chats()).extracting(MemoryService.ChatSummary::chatId).doesNotContain(CHAT);
    }

    @Test
    void memoryToolAndContextShareOnlyFactsFromTheCurrentChat(
            @Autowired MemoryTool tool, @Autowired MemoryService memories, @Autowired SemanticMemory semantic) {
        ToolHost host = mock(ToolHost.class);
        when(host.chatId()).thenReturn(CHAT);
        memories.addSemantic("p:notes", "other");
        var added = tool.run(host, """
                {"action":"add","content":"  likes   tea  "}""");
        long id = memories.addSemantic(CHAT, "likes tea").getId();

        assertThat(added.text()).isEqualTo("Memory saved: id=" + id);
        assertThat(memories.listSemantic(CHAT)).hasSize(1);
        assertThat(memories.deleteSemantic("p:notes", id)).isFalse();
        assertThat(semantic.context(CHAT))
                .containsExactly(new TextPacket("[Semantic memory]\n- id=" + id + ": likes tea"));
        var search = tool.run(host, """
                {"action":"search","keyword":" "}""");
        assertThat(search.text()).isEqualTo("id=" + id + ": likes tea");
        var deleted = tool.run(host, """
                {"action":"delete","id":%d}""".formatted(id));
        assertThat(deleted.error()).isFalse();
        assertThat(tool.run(host, """
                {"action":"update","id":%d,"content":"missing"}""".formatted(id)).error()).isTrue();
        assertThat(semantic.context(CHAT)).isEmpty();
        assertThat(memories.listSemantic("p:notes")).hasSize(1);
    }
}
