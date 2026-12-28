package com.zincoid.nullbot.core.module.config;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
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
        if (groupId == null || groupId.isBlank()) throw BotException.invalid("Missing key: groupId");
        return cache.get(groupId, this::load);
    }

    @Override
    public void update(GroupSettings changes) {
        if (changes == null) throw BotException.invalid("Missing key: setting");
        String groupId = changes.groupId();
        if (groupId == null || groupId.isBlank()) throw BotException.invalid("Missing key: groupId");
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
                .aiAutoChatEnabled(changes.aiAutoChatEnabled())
                .aiChatFrequency(frequency)
                .aiInjectionGuardEnabled(changes.aiInjectionGuardEnabled())
                .aiEpisodicMemoryEnabled(changes.aiEpisodicMemoryEnabled())
                .aiSemanticMemoryEnabled(changes.aiSemanticMemoryEnabled())
                .build();
        GroupSetting existing = find(groupId);
        if (existing == null) {
            groupSettingMapper.insert(row);
            log.info("Group setting created: {}", groupId);
        } else {
            row.setId(existing.getId());
            if (groupSettingMapper.updateById(row) == 0 && groupSettingMapper.selectById(row.getId()) == null) {
                throw BotException.internal("Group setting not found: " + groupId);
            }
            log.info("Group setting updated: {}", groupId);
        }
        cache.invalidate(groupId);
    }

    private GroupSetting find(String groupId) {
        return groupSettingMapper.selectOne(Wrappers.lambdaQuery(GroupSetting.class)
                .eq(GroupSetting::getGroupId, groupId));
    }

    private GroupSettings load(String groupId) {
        GroupSetting setting = find(groupId);
        if (setting != null) return snapshot(setting);
        setting = GroupSetting.builder()
                .groupId(groupId)
                .language(Language.AUTO)
                .joinNoticeEnabled(false)
                .leaveNoticeEnabled(false)
                .antiRecallEnabled(false)
                .limitEnabled(true)
                .limitScope(LimitScope.USER)
                .limitCapacity(5)
                .limitRefill(2)
                .limitInterval(1)
                .aiEffort(Effort.HIGH)
                .aiAutoChatEnabled(false)
                .aiChatFrequency(0.001)
                .aiInjectionGuardEnabled(true)
                .aiEpisodicMemoryEnabled(false)
                .aiSemanticMemoryEnabled(false)
                .build();
        groupSettingMapper.insert(setting);
        log.info("Group setting created: {}", groupId);
        return snapshot(setting);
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
                .aiChatFrequency(setting.getAiChatFrequency())
                .aiInjectionGuardEnabled(setting.getAiInjectionGuardEnabled())
                .aiEpisodicMemoryEnabled(setting.getAiEpisodicMemoryEnabled())
                .aiSemanticMemoryEnabled(setting.getAiSemanticMemoryEnabled())
                .build();
    }
}
