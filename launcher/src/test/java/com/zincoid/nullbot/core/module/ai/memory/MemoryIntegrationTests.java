package com.zincoid.nullbot.core.module.ai.memory;

import com.zincoid.nullbot.api.ai.message.AiMsg;
import com.zincoid.nullbot.api.ai.tool.ToolHost;
import com.zincoid.nullbot.core.bot.aichat.tool.MemoryTool;
import com.zincoid.nullbot.core.module.ai.context.TextPacket;
import com.zincoid.nullbot.core.module.content.MessageService;
import com.zincoid.nullbot.core.platform.persistence.enums.ChatType;
import com.zincoid.nullbot.core.platform.persistence.enums.MessageRole;
import com.zincoid.nullbot.core.platform.persistence.po.Message;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class MemoryIntegrationTests {

    private static final String CHAT = "g:notes";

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
        assertThat(semantic.context(CHAT)).isEmpty();
        assertThat(memories.listSemantic("p:notes")).hasSize(1);
    }
}
