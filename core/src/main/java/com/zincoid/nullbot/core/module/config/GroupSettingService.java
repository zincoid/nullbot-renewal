package com.zincoid.nullbot.core.module.config;

import com.zincoid.nullbot.api.exception.BotException;
import com.zincoid.nullbot.api.model.Effort;
import com.zincoid.nullbot.api.model.GroupSettings;
import com.zincoid.nullbot.api.model.Language;
import com.zincoid.nullbot.api.model.LimitScope;
import com.zincoid.nullbot.api.service.GroupSettingOperations;
import com.zincoid.nullbot.core.platform.persistence.CommittedCache;
import com.zincoid.nullbot.core.platform.persistence.mapper.GroupSettingMapper;
import com.zincoid.nullbot.core.platform.persistence.po.GroupSetting;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import static java.util.Objects.requireNonNullElse;

/**
 * 读取群设置并按需更新指定字段。
 * <p>Reads group settings and updates the supplied fields.</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class GroupSettingService implements GroupSettingOperations {

    private final GroupSettingMapper groupSettingMapper;
    private final CommittedCache<String, GroupSettings> cache = new CommittedCache<>();

    @Override
    public GroupSettings get(String groupId) {
        requireGroupId(groupId);
        return cache.get(groupId, this::load);
    }

    @Override
    @Transactional
    public void update(GroupSettings changes) {
        if (changes == null) throw BotException.invalid("Missing key: setting");
        String groupId = changes.groupId();
        requireGroupId(groupId);
        requirePositive("limitCapacity", changes.limitCapacity());
        requirePositive("limitRefill", changes.limitRefill());
        Integer interval = changes.limitInterval();
        requirePositive("limitInterval", interval);
        if (interval != null && interval > GroupSettings.MAX_LIMIT_INTERVAL_MINUTES) {
            throw BotException.invalid("limitInterval must not exceed " + GroupSettings.MAX_LIMIT_INTERVAL_MINUTES);
        }
        Double frequency = changes.aiChatFrequency();
        if (frequency != null && (!Double.isFinite(frequency) || frequency < 0 || frequency > 1)) {
            throw BotException.invalid("aiChatFrequency must be between 0 and 1");
        }

        GroupSettings empty = GroupSettings.builder(groupId).build();
        if (changes.equals(empty)) return;
        if (groupSettingMapper.selectById(groupId) == null) {
            if (withDefaults(changes).equals(withDefaults(empty))) return;
            // 并发建行只补主键，后续更新只写本次明确传入的字段。
            groupSettingMapper.insertIfAbsent(groupId);
        }

        GroupSetting row = GroupSetting.builder()
                .groupId(groupId)
                .language(changes.language())
                .joinNoticeEnabled(changes.joinNoticeEnabled())
                .leaveNoticeEnabled(changes.leaveNoticeEnabled())
                .antiRecallEnabled(changes.antiRecallEnabled())
                .limitEnabled(changes.limitEnabled())
                .limitScope(changes.limitScope())
                .limitCapacity(changes.limitCapacity())
                .limitRefill(changes.limitRefill())
                .limitInterval(interval)
                .aiPrompt(changes.aiPrompt())
                .aiEffort(changes.aiEffort())
                .aiInjectionGuardEnabled(changes.aiInjectionGuardEnabled())
                .aiEpisodicMemoryEnabled(changes.aiEpisodicMemoryEnabled())
                .aiSemanticMemoryEnabled(changes.aiSemanticMemoryEnabled())
                .aiAutoChatEnabled(changes.aiAutoChatEnabled())
                .aiAutoChatFrequency(frequency)
                .build();
        groupSettingMapper.updateById(row);
        cache.invalidate(groupId);
        log.info("Group setting updated: {}", groupId);
    }

    private GroupSettings load(String groupId) {
        GroupSetting setting = groupSettingMapper.selectById(groupId);
        return setting == null ? withDefaults(GroupSettings.builder(groupId).build()) : snapshot(setting);
    }

    private static GroupSettings withDefaults(GroupSettings values) {
        String prompt = values.aiPrompt();
        return GroupSettings.builder(values.groupId())
                .language(requireNonNullElse(values.language(), Language.AUTO))
                .joinNoticeEnabled(requireNonNullElse(values.joinNoticeEnabled(), false))
                .leaveNoticeEnabled(requireNonNullElse(values.leaveNoticeEnabled(), false))
                .antiRecallEnabled(requireNonNullElse(values.antiRecallEnabled(), false))
                .limitEnabled(requireNonNullElse(values.limitEnabled(), true))
                .limitScope(requireNonNullElse(values.limitScope(), LimitScope.USER))
                .limitCapacity(requireNonNullElse(values.limitCapacity(), 5))
                .limitRefill(requireNonNullElse(values.limitRefill(), 2))
                .limitInterval(requireNonNullElse(values.limitInterval(), 1))
                .aiPrompt(prompt == null || prompt.isBlank() ? null : prompt)
                .aiEffort(requireNonNullElse(values.aiEffort(), Effort.HIGH))
                .aiInjectionGuardEnabled(requireNonNullElse(values.aiInjectionGuardEnabled(), true))
                .aiEpisodicMemoryEnabled(requireNonNullElse(values.aiEpisodicMemoryEnabled(), false))
                .aiSemanticMemoryEnabled(requireNonNullElse(values.aiSemanticMemoryEnabled(), false))
                .aiAutoChatEnabled(requireNonNullElse(values.aiAutoChatEnabled(), false))
                .aiChatFrequency(requireNonNullElse(values.aiChatFrequency(), 0.001))
                .build();
    }

    private static void requireGroupId(String groupId) {
        if (groupId == null || groupId.isBlank()) throw BotException.invalid("Missing key: groupId");
        if (groupId.length() > 64) throw BotException.invalid("groupId must not exceed 64 characters");
    }

    private static void requirePositive(String key, Integer value) {
        if (value != null && value <= 0) throw BotException.invalid(key + " must be positive");
    }

    private static GroupSettings snapshot(GroupSetting setting) {
        return GroupSettings.builder(setting.getGroupId())
                .language(setting.getLanguage())
                .joinNoticeEnabled(setting.getJoinNoticeEnabled())
                .leaveNoticeEnabled(setting.getLeaveNoticeEnabled())
                .antiRecallEnabled(setting.getAntiRecallEnabled())
                .limitEnabled(setting.getLimitEnabled())
                .limitScope(setting.getLimitScope())
                .limitCapacity(setting.getLimitCapacity())
                .limitRefill(setting.getLimitRefill())
                .limitInterval(setting.getLimitInterval())
                .aiPrompt(setting.getAiPrompt())
                .aiEffort(setting.getAiEffort())
                .aiAutoChatEnabled(setting.getAiAutoChatEnabled())
                .aiChatFrequency(setting.getAiAutoChatFrequency())
                .aiInjectionGuardEnabled(setting.getAiInjectionGuardEnabled())
                .aiEpisodicMemoryEnabled(setting.getAiEpisodicMemoryEnabled())
                .aiSemanticMemoryEnabled(setting.getAiSemanticMemoryEnabled())
                .build();
    }
}
