package com.zincoid.nullbot.core.module.setting;

import com.zincoid.nullbot.core.platform.persistence.enums.ChatType;
import com.zincoid.nullbot.core.platform.persistence.enums.Effort;
import com.zincoid.nullbot.core.platform.persistence.po.GroupSetting;
import com.zincoid.nullbot.core.platform.persistence.po.UserSetting;
import com.zincoid.nullbot.core.platform.util.ChatIds;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * 将群设置和私聊设置转换为一次对话使用的 AI 配置快照。
 * <p>Resolves a consistent set of AI options from either group or private chat settings.</p>
 */
@Component
@RequiredArgsConstructor
public class ChatSettings {

    private final GroupSettingService groups;
    private final UserSettingService users;

    /**
     * 读取会话的 AI 设置，未知会话默认关闭记忆。
     * <p>Reads the chat's AI settings with memory disabled for unknown chats.</p>
     *
     * @param chatId the composite chat id
     * @return the settings snapshot
     */
    public Profile get(String chatId) {
        ChatType type = ChatIds.type(chatId);
        String id = ChatIds.rawId(chatId);
        if (type == null || id == null || id.isBlank()) return Profile.DEFAULT;
        return switch (type) {
            case GROUP -> {
                GroupSetting group = groups.get(id);
                yield new Profile(group.getAiPrompt(), group.getAiEffort(), group.getAiInjectionGuardEnabled(),
                        group.getAiEpisodicMemoryEnabled(), group.getAiSemanticMemoryEnabled());
            }
            case PRIVATE -> {
                UserSetting user = users.get(id);
                yield new Profile(user.getPrivateAiPrompt(), user.getPrivateAiEffort(),
                        user.getPrivateAiInjectionGuardEnabled(), user.getPrivateAiEpisodicMemoryEnabled(),
                        user.getPrivateAiSemanticMemoryEnabled());
            }
        };
    }

    /**
     * 会话级 AI 设置。
     * <p>Chat-specific AI settings.</p>
     *
     * @param prompt         the custom prompt, if any
     * @param effort         the requested reasoning effort
     * @param guard          whether the input guard is enabled
     * @param episodicMemory whether summaries are enabled
     * @param semanticMemory whether long-term facts are enabled
     */
    public record Profile(String prompt, Effort effort, boolean guard, boolean episodicMemory, boolean semanticMemory) {

        private static final Profile DEFAULT = new Profile(null, Effort.HIGH, true, false, false);
    }
}
