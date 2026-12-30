package com.zincoid.nullbot.core.module.ai.agent;

import com.zincoid.nullbot.api.ai.message.AiMsg;
import com.zincoid.nullbot.api.ai.message.UserMsg;
import com.zincoid.nullbot.api.ai.model.Model;
import com.zincoid.nullbot.api.ai.model.ModelResponse;
import com.zincoid.nullbot.api.ai.model.ModelUsage;
import com.zincoid.nullbot.api.ai.tool.Tool;
import com.zincoid.nullbot.api.ai.tool.ToolCall;
import com.zincoid.nullbot.api.ai.tool.ToolDefinition;
import com.zincoid.nullbot.api.ai.tool.ToolHost;
import com.zincoid.nullbot.api.ai.tool.ToolResult;
import com.zincoid.nullbot.api.exception.BotException;
import com.zincoid.nullbot.api.model.Effort;
import com.zincoid.nullbot.core.module.ai.context.ChatContextBuilder;
import com.zincoid.nullbot.core.module.ai.context.ImagePacket;
import com.zincoid.nullbot.core.module.ai.context.TextPacket;
import com.zincoid.nullbot.core.module.ai.memory.EpisodicMemory;
import com.zincoid.nullbot.core.module.ai.memory.SemanticMemory;
import com.zincoid.nullbot.core.module.ai.memory.WorkingMemory;
import com.zincoid.nullbot.core.module.ai.tool.ToolRegistry;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ChatAgentTests {

    private final ToolHost host = mock(ToolHost.class);
    private final Tool tool = mock(Tool.class);
    private final ToolDefinition definition = ToolDefinition.builder("lookup", "Find images").build();

    @Test
    void toolRoundsPreserveCallIdsImagesAndReasoningAndSumPartialUsage() {
        ToolCall first = new ToolCall("call-1", "lookup", "{\"page\":1}");
        ToolCall second = new ToolCall("call-2", "lookup", "{\"page\":2}");
        List<String> images = List.of("https://example.org/image");
        when(tool.run(host, first.args())).thenReturn(ToolResult.success("Found", images));
        when(tool.run(host, second.args())).thenReturn(ToolResult.error("No more pages"));
        List<List<AiMsg>> rounds = new ArrayList<>();
        Model model = request -> {
            assertThat(request.tools()).containsExactly(definition);
            rounds.add(List.copyOf(request.messages()));
            return switch (rounds.size()) {
                case 1 -> ModelResponse.tool(List.of(first), "search", new ModelUsage(10, 3));
                case 2 -> ModelResponse.tool(List.of(second), "next", new ModelUsage(null, 2));
                case 3 -> ModelResponse.text("Done", "summary", new ModelUsage(15, null));
                default -> throw new AssertionError("Unexpected model invocation");
            };
        };

        ChatResult result = chat(model, 3);

        assertThat(rounds.getFirst()).containsExactly(AiMsg.user("Find images"));
        assertThat(rounds.get(1)).containsExactly(
                AiMsg.user("Find images"),
                AiMsg.assistant(List.of(first)).withReasoning("search"),
                AiMsg.tool("call-1", "Found"),
                AiMsg.user(null, "Image(s) from tool \"lookup\"", images));
        assertThat(rounds.getLast())
                .hasSize(6)
                .startsWith(rounds.get(1).toArray(AiMsg[]::new))
                .endsWith(AiMsg.assistant(List.of(second)).withReasoning("next"),
                        AiMsg.tool("call-2", "Error: No more pages"));
        verify(host).reasoning("search");
        verify(host).reasoning("next");
        assertThat(result).isEqualTo(new ChatResult("Done", "summary", new ModelUsage(25, 5), false));
    }

    @Test
    void finalMessageFromToolStopsTheLoopWithoutAnotherModelRequest() {
        ToolCall call = new ToolCall("final", "lookup", "{}");
        when(tool.run(host, call.args())).thenReturn(ToolResult.success("Sent"));
        when(host.finalSent()).thenReturn(true);
        ModelUsage usage = new ModelUsage(9, 2);

        ChatResult result = chat(request -> ModelResponse.tool(List.of(call), null, usage), 3);

        verify(tool).run(host, call.args());
        assertThat(result).isEqualTo(ChatResult.sent(usage));
    }

    @Test
    void finalSendStopsTheCurrentBatchButAnErrorDoesNot() {
        var failed = new ToolCall("first", "lookup", "{\"page\":1}");
        var sent = new ToolCall("second", "lookup", "{\"page\":2}");
        var skipped = new ToolCall("third", "lookup", "{\"page\":3}");
        when(tool.run(host, failed.args())).thenReturn(ToolResult.error("Send failed"));
        when(tool.run(host, sent.args())).thenAnswer(_ -> {
            when(host.finalSent()).thenReturn(true);
            return ToolResult.success("Sent");
        });
        ModelUsage usage = new ModelUsage(8, 4);

        ChatResult result = chat(_ -> ModelResponse.tool(List.of(failed, sent, skipped), null, usage), 2);

        verify(tool).run(host, failed.args());
        verify(tool).run(host, sent.args());
        verify(tool, never()).run(host, skipped.args());
        assertThat(result).isEqualTo(ChatResult.sent(usage));
    }

    @Test
    void disabledToolsDoNotAddTheLimitPrompt() {
        ChatResult result = chat(request -> {
            assertThat(request.tools()).isEmpty();
            assertThat(request.messages()).containsExactly(AiMsg.user("Find images"));
            return ModelResponse.text("Direct", null, null);
        }, 0);

        assertThat(result).isEqualTo(new ChatResult("Direct", null, null, false));
    }

    @Test
    void finalRoundOmitsToolsAndKeepsResultsBeforeImages() {
        var image = new ToolCall("image", "lookup", "{}");
        var memory = new ToolCall("blocked", "memory", """
                {"action":"update","id":1,"content":"tea"}""");
        var unknown = new ToolCall("unknown", "missing", "{}");
        var calls = List.of(image, memory, unknown);
        var urls = List.of("https://example.org/image");
        when(tool.run(host, "{}")).thenReturn(ToolResult.success("OK", urls));

        ChatResult result = chat(request -> {
            if (!request.tools().isEmpty()) return ModelResponse.tool(calls, "plan", new ModelUsage(8, 2));
            assertThat(request.messages()).hasSize(7).startsWith(
                    AiMsg.user("Find images"), AiMsg.assistant(calls).withReasoning("plan"),
                    AiMsg.tool("image", "OK"), AiMsg.tool("blocked", "Error: Memory is disabled"),
                    AiMsg.tool("unknown", "Error: Tool not found"),
                    AiMsg.user(null, "Image(s) from tool \"lookup\"", urls));
            assertThat(request.messages().getLast()).isInstanceOfSatisfying(UserMsg.class,
                    prompt -> assertThat(prompt.content()).contains("maximum number of tool call rounds"));
            return ModelResponse.text("Answer", "final", new ModelUsage(12, 3));
        }, 1);

        verify(tool).run(host, "{}");
        assertThat(result).isEqualTo(new ChatResult("Answer", "final", new ModelUsage(20, 5), false));
    }

    @Test
    void contextAndMemoryAreCombinedForTheHostChat() {
        when(host.chatId()).thenReturn("p:42");
        WorkingMemory working = mock(WorkingMemory.class);
        EpisodicMemory episodic = mock(EpisodicMemory.class);
        SemanticMemory semantic = mock(SemanticMemory.class);
        when(working.read("p:42")).thenReturn(List.of(AiMsg.user("question")));
        when(episodic.context("p:42")).thenReturn(List.of(new TextPacket("summary")));
        when(semantic.context("p:42")).thenReturn(List.of(new TextPacket("facts")));
        var definition = ToolDefinition.builder("memory", "Store a fact").build();
        when(tool.definition()).thenReturn(definition);
        Model model = request -> {
            assertThat(request.messages()).containsExactly(
                    AiMsg.system("prompt\n\nsummary\n\nfacts"), AiMsg.user("question"),
                    AiMsg.user(null, "photo", List.of("image")));
            assertThat(request.tools()).containsExactly(definition);
            return ModelResponse.text("Answer", null, null);
        };
        var agent = new ChatAgent(model, working, episodic, semantic,
                new ToolRegistry(List.of(tool)), new ChatContextBuilder());

        agent.chat(new ChatOptions(Effort.MEDIUM, 256, 1, true, true), host,
                List.of(new TextPacket("prompt"), new ImagePacket("image", "photo")));
    }

    @Test
    void emptyRepliesRemainExternalErrors() {
        assertThatThrownBy(() -> chat(_ -> ModelResponse.text(" ", null, null), 0))
                .isInstanceOfSatisfying(BotException.class,
                        error -> assertThat(error.kind()).isEqualTo(BotException.Kind.EXTERNAL))
                .hasMessage("Empty AI response");
    }

    private ChatResult chat(Model model, int maxToolCalls) {
        when(tool.definition()).thenReturn(definition);
        when(host.chatId()).thenReturn("test");
        WorkingMemory workingMemory = mock(WorkingMemory.class);
        when(workingMemory.read("test")).thenReturn(List.of(AiMsg.user("Find images")));
        ChatAgent agent = new ChatAgent(model, workingMemory,
                mock(EpisodicMemory.class), mock(SemanticMemory.class),
                new ToolRegistry(List.of(tool)), new ChatContextBuilder());
        return agent.chat(new ChatOptions(Effort.MEDIUM, 256, maxToolCalls, false, false), host, List.of());
    }
}
