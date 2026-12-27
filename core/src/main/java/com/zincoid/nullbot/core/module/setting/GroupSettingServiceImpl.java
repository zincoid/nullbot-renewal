package com.zincoid.nullbot.core.module.setting;

import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.zincoid.nullbot.api.exception.BotException;
import com.zincoid.nullbot.api.model.Effort;
import com.zincoid.nullbot.api.model.GroupSettings;
import com.zincoid.nullbot.api.model.Language;
import com.zincoid.nullbot.api.model.LimitScope;
import com.zincoid.nullbot.core.platform.persistence.mapper.GroupSettingMapper;
import com.zincoid.nullbot.core.platform.persistence.po.GroupSetting;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * {@link GroupSettingService} 的默认实现。
 * <p>Default implementation of {@link GroupSettingService}.</p>
 */
@Slf4j
@Service
public class GroupSettingServiceImpl extends ServiceImpl<GroupSettingMapper, GroupSetting>
        implements GroupSettingService {

    private final Map<String, GroupSettings> cache = new ConcurrentHashMap<>();

    // ════ Get ═════════════════════

    @Override
    public GroupSettings get(String groupId) {
        if (groupId == null || groupId.isBlank()) throw BotException.invalid("Missing key: groupId");
        return cache.computeIfAbsent(groupId, this::load);
    }

    // ════ Update ══════════════════

    @Override
    public void update(GroupSettings changes) {
        if (changes == null) throw BotException.invalid("Missing key: setting");
        String groupId = changes.groupId();
        if (groupId == null || groupId.isBlank()) throw BotException.invalid("Missing key: groupId");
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
                .limitInterval(changes.limitInterval())
                .aiPrompt(changes.aiPrompt())
                .aiEffort(changes.aiEffort())
                .aiAutoChatEnabled(changes.aiAutoChatEnabled())
                .aiChatFrequency(changes.aiChatFrequency())
                .aiInjectionGuardEnabled(changes.aiInjectionGuardEnabled())
                .aiEpisodicMemoryEnabled(changes.aiEpisodicMemoryEnabled())
                .aiSemanticMemoryEnabled(changes.aiSemanticMemoryEnabled())
                .build();
        GroupSetting existing = lambdaQuery().eq(GroupSetting::getGroupId, groupId).one();
        if (existing == null) {
            save(row);
            log.info("Group setting created: {}", groupId);
        } else {
            row.setId(existing.getId());
            updateById(row);
            log.info("Group setting updated: {}", groupId);
        }
        GroupSetting stored = getById(row.getId());
        if (stored == null) throw BotException.internal("Group setting not found: " + groupId);
        cache.put(groupId, snapshot(stored));
    }

    // ════ Helpers ═════════════════

    private GroupSettings load(String groupId) {
        GroupSetting setting = lambdaQuery().eq(GroupSetting::getGroupId, groupId).one();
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
        save(setting);
        log.info("Group setting created: {}", groupId);
        return snapshot(setting);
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
