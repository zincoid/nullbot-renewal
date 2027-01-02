package com.zincoid.nullbot.core.module.ai.agent;

import com.zincoid.nullbot.api.ai.message.AiMsg;
import com.zincoid.nullbot.api.ai.model.Model;
import com.zincoid.nullbot.api.ai.model.ModelRequest;
import com.zincoid.nullbot.api.ai.model.ModelResponse;
import com.zincoid.nullbot.api.ai.model.ModelUsage;
import com.zincoid.nullbot.api.ai.tool.Tool;
import com.zincoid.nullbot.api.ai.tool.ToolCall;
import com.zincoid.nullbot.api.ai.tool.ToolDefinition;
import com.zincoid.nullbot.api.ai.tool.ToolHost;
import com.zincoid.nullbot.api.ai.tool.ToolResult;
import com.zincoid.nullbot.core.module.ai.context.ChatContextBuilder;
import com.zincoid.nullbot.core.module.ai.context.ContextPacket;
import com.zincoid.nullbot.core.module.ai.memory.EpisodicMemory;
import com.zincoid.nullbot.core.module.ai.memory.SemanticMemory;
import com.zincoid.nullbot.core.module.ai.memory.WorkingMemory;
import com.zincoid.nullbot.core.module.ai.tool.ToolRegistry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * 结合会话记忆和工具结果生成回复，限制每次对话的工具轮次。
 * <p>Generates a reply from chat memory and tool results within a bounded number of tool rounds.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ChatAgent {

    private static final String MEMORY_TOOL = "memory";
    private static final String TOOL_LIMIT_PROMPT = """
            The maximum number of tool call rounds has been reached.
            Please provide the final answer based on the available information.
            Do not call any more tools!!!""";

    private final Model model;
    private final WorkingMemory workingMemory;
    private final EpisodicMemory episodicMemory;
    private final SemanticMemory semanticMemory;
    private final ToolRegistry toolRegistry;
    private final ChatContextBuilder contextBuilder;

    /**
     * 读取会话记忆并执行工具轮次，达到上限后只请求最终回复。
     * <p>Loads chat memory and runs tool rounds, requesting only a final reply at the limit.
     *
     * @param options the model and memory options
     * @param host    the tool host for the current chat
     * @param context the prompt and image packets
     * @return the reply or confirmation that a tool already sent it
     */
    public ChatResult chat(ChatOptions options, ToolHost host, List<ContextPacket> context) {
        String chatId = host.chatId();
        List<AiMsg> history = workingMemory.read(chatId);
        List<ContextPacket> packets = new ArrayList<>(context);
        if (options.episodicMemoryEnabled()) {
            packets.addAll(episodicMemory.context(chatId));
        }
        if (options.semanticMemoryEnabled()) {
            packets.addAll(semanticMemory.context(chatId));
        }
        List<AiMsg> messages = contextBuilder.build(history, packets);

        ModelUsage usage = null;
        for (int round = 0; ; round++) {
            boolean finalRound = round == options.maxToolCalls();
            if (finalRound && round > 0) {
                log.warn("Tool call limit reached: {}", round);
                messages.add(AiMsg.user(TOOL_LIMIT_PROMPT));
            }
            ModelResponse response = model.invoke(ModelRequest.of(
                    messages, finalRound ? List.of() : tools(options), options.effort(), options.maxTokens()));
            usage = ModelUsage.plus(usage, response.usage());
            if (finalRound || response.toolCalls().isEmpty()) return ChatResult.reply(response, usage);

            log.info("Tool round {}: {} call(s)", round + 1, response.toolCalls().size());
            boolean finalSent = runTools(response, host, options, messages);
            if (finalSent) {
                log.info("Tool loop ended: final message sent");
                return ChatResult.sent(usage);
            }
        }
    }

    private List<ToolDefinition> tools(ChatOptions options) {
        List<ToolDefinition> definitions = toolRegistry.getDefinitions();
        if (options.semanticMemoryEnabled()) return definitions;
        return definitions.stream()
                .filter(definition -> !MEMORY_TOOL.equals(definition.name()))
                .toList();
    }

    private boolean runTools(
            ModelResponse response, ToolHost host, ChatOptions options, List<AiMsg> messages) {
        messages.add(AiMsg.assistant(response.toolCalls()).withReasoning(response.reasoning()));
        host.reasoning(response.reasoning());
        // Defer images so all tool results immediately follow the tool calls
        List<AiMsg> images = new ArrayList<>();
        for (ToolCall call : response.toolCalls()) {
            ToolResult result = execute(call, host, options);
            if (host.finalSent()) return true;
            String text = result.error() ? "Error: " + result.text() : result.text();
            messages.add(AiMsg.tool(call.id(), text));
            if (!result.images().isEmpty()) {
                images.add(AiMsg.user(null, "Image(s) from tool \"%s\"".formatted(call.name()), result.images()));
            }
        }
        messages.addAll(images);
        return false;
    }

    private ToolResult execute(ToolCall call, ToolHost host, ChatOptions options) {
        if (!options.semanticMemoryEnabled() && MEMORY_TOOL.equals(call.name())) {
            return ToolResult.error("Memory is disabled");
        }
        Tool tool = toolRegistry.get(call.name());
        if (tool == null) return ToolResult.error("Tool not found");
        try {
            ToolResult result = tool.run(host, call.args());
            log.info("Tool {}: {}", call.name(), summary(result));
            return result;
        } catch (Exception e) {
            log.warn("Tool {} failed: {}", call.name(), e.getMessage());
            return ToolResult.error(e.getMessage());
        }
    }

    private static String summary(ToolResult result) {
        String text = result.text() == null ? "" : result.text().replaceAll("\\s+", " ");
        if (text.length() > 200) {
            text = "%s...".formatted(text.substring(0, 200));
        }
        if (result.images().isEmpty()) return text;
        int count = result.images().size();
        return "%s (+%d image%s)".formatted(text, count, count == 1 ? "" : "s");
    }
}
