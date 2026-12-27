package com.zincoid.nullbot.core.module.ai.agent;

import com.zincoid.nullbot.api.ai.message.AiMsg;
import com.zincoid.nullbot.api.ai.model.Model;
import com.zincoid.nullbot.api.ai.model.ModelResponse;
import com.zincoid.nullbot.api.ai.model.ModelUsage;
import com.zincoid.nullbot.api.ai.tool.Tool;
import com.zincoid.nullbot.api.ai.tool.ToolCall;
import com.zincoid.nullbot.api.ai.tool.ToolDefinition;
import com.zincoid.nullbot.api.ai.tool.ToolHost;
import com.zincoid.nullbot.api.ai.tool.ToolResult;
import com.zincoid.nullbot.api.model.Effort;
import com.zincoid.nullbot.core.module.ai.context.ContextManager;
import com.zincoid.nullbot.core.module.ai.memory.EpisodicMemory;
import com.zincoid.nullbot.core.module.ai.memory.SemanticMemory;
import com.zincoid.nullbot.core.module.ai.memory.WorkingMemory;
import com.zincoid.nullbot.core.module.ai.tool.ToolRegistry;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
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

        ChatRes result = chat(model);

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
        assertThat(result).isEqualTo(new ChatRes("Done", "summary", new ModelUsage(25, 5), false));
    }

    @Test
    void finalMessageFromToolStopsTheLoopWithoutAnotherModelRequest() {
        ToolCall call = new ToolCall("final", "lookup", "{}");
        when(tool.run(host, call.args())).thenReturn(ToolResult.success("Sent"));
        when(host.finalSent()).thenReturn(true);
        ModelUsage usage = new ModelUsage(9, 2);

        ChatRes result = chat(request -> ModelResponse.tool(List.of(call), null, usage));

        verify(tool).run(host, call.args());
        assertThat(result).isEqualTo(ChatRes.sent(usage));
    }

    private ChatRes chat(Model model) {
        when(tool.definition()).thenReturn(definition);
        WorkingMemory workingMemory = mock(WorkingMemory.class);
        when(workingMemory.read("test")).thenReturn(List.of(AiMsg.user("Find images")));
        ChatAgent agent = new ChatAgent(model, workingMemory,
                mock(EpisodicMemory.class), mock(SemanticMemory.class),
                new ToolRegistry(List.of(tool)), new ContextManager());
        return agent.chat("test")
                .options(new ChatOptions(Effort.MEDIUM, 256, 3, false, false))
                .tool(host)
                .call();
    }
}
