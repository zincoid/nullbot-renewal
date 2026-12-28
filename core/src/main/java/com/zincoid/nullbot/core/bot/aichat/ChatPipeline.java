package com.zincoid.nullbot.core.bot.aichat;

import com.zincoid.nullbot.api.ai.model.ModelUsage;
import com.zincoid.nullbot.api.ai.tool.ToolHost;
import com.zincoid.nullbot.core.module.ai.agent.ChatAgent;
import com.zincoid.nullbot.core.module.ai.agent.ChatOptions;
import com.zincoid.nullbot.core.module.ai.agent.ChatResult;
import com.zincoid.nullbot.core.module.ai.context.ContextPacket;
import com.zincoid.nullbot.core.module.config.ChatAiSettingsResolver;
import com.zincoid.nullbot.core.module.config.ConfigKey;
import com.zincoid.nullbot.core.module.config.ConfigService;
import com.zincoid.nullbot.core.module.usage.AiUsageService;
import com.zincoid.nullbot.core.platform.persistence.enums.AiSource;
import com.zincoid.nullbot.core.platform.runtime.ChatLocks;
import com.zincoid.nullbot.spi.event.BotEvent;
import com.zincoid.nullbot.spi.event.MsgEvent;
import com.zincoid.nullbot.spi.model.MsgContent;
import com.zincoid.nullbot.spi.port.BotClient;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * 机器人聊天流水线：锁定会话、调用模型、发送并写回回复。
 * <p>Bot chat pipeline: locks the chat, invokes the model, sends and stores the reply.</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ChatPipeline {

    private final ChatLocks locks = new ChatLocks();

    private final ChatAgent chatAgent;
    private final ConfigService configService;
    private final ChatAiSettingsResolver settings;
    private final AiUsageService aiUsageService;
    private final PromptInjectionGuard injectionGuard;
    private final ChatImages chatImages;
    private final ChatActions chatActions;

    /**
     * 按触发事件执行一次 AI 回复，被注入防护拦截时返回 false。
     * <p>Runs a chat turn unless the injection guard blocks the message.</p>
     *
     * @param client the outbound port
     * @param event  the triggering event
     * @param source the trigger source
     * @return true when the AI turn ran, false when the message was blocked by the injection guard
     */
    public boolean chat(BotClient client, BotEvent event, AiSource source) {
        ChatTurn turn = ChatTurn.of(client, event, source);
        ChatAiSettingsResolver.Profile profile = settings.resolve(turn.chatId());
        if (event instanceof MsgEvent message && profile.guard() && injectionGuard.check(message.content().text())) {
            log.info("Injection blocked: chat={}", turn.chatId());
            return false;
        }
        ChatOptions options = options(profile);
        List<ContextPacket> context = new ArrayList<>(ChatPrompt.context(
                event, source, profile.prompt(), configService.getString(ConfigKey.AI_DEFAULT_PROMPT)));
        context.addAll(chatImages.context(client, event));
        ToolHost host = new ChatToolHost(turn, chatActions);
        return locks.call(turn.chatId(), () -> {
            ChatResult result = chatAgent.chat(options, host, context);
            recordUsage(turn, result.usage());
            if (result.finalSent()) return true;
            String cleaned = ChatText.clean(result.content());
            if (!cleaned.isBlank()) {
                chatActions.deliver(turn, MsgContent.of(cleaned), result.reasoning());
            }
            return true;
        });
    }

    /**
     * 读取单次对话的调用参数。
     * <p>Reads the invocation options for one conversation.</p>
     *
     * @param profile the chat profile
     * @return the agent options
     */
    private ChatOptions options(ChatAiSettingsResolver.Profile profile) {
        return new ChatOptions(
                profile.effort(),
                configService.getInt(ConfigKey.AI_CHAT_MAX_TOKENS),
                configService.getInt(ConfigKey.AI_CHAT_MAX_TOOL_CALLS),
                profile.episodicMemory(),
                profile.semanticMemory());
    }

    /**
     * 记录一次 AI 回合的用量，失败时不影响对话。
     * <p>Records one AI turn usage; failures do not affect the conversation.</p>
     *
     * @param turn  the turn data
     * @param usage the token usage, nullable
     */
    private void recordUsage(ChatTurn turn, ModelUsage usage) {
        try {
            aiUsageService.increase(
                    turn.chatType(),
                    turn.targetId(),
                    turn.event().userId(),
                    turn.source(),
                    usage == null ? null : usage.inputTokens(),
                    usage == null ? null : usage.outputTokens());
        } catch (RuntimeException e) {
            log.warn("Failed to record AI usage: {}", e.getMessage());
        }
    }
}
