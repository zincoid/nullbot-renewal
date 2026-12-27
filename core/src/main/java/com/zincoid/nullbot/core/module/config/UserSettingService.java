package com.zincoid.nullbot.core.module.config;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.zincoid.nullbot.api.exception.BotException;
import com.zincoid.nullbot.api.model.Effort;
import com.zincoid.nullbot.api.model.UserSettings;
import com.zincoid.nullbot.api.service.UserSettingOperations;
import com.zincoid.nullbot.core.platform.persistence.CommittedCache;
import com.zincoid.nullbot.core.platform.persistence.mapper.UserSettingMapper;
import com.zincoid.nullbot.core.platform.persistence.po.UserSetting;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * 读取用户设置并按需更新指定字段。
 * <p>Reads user settings and updates the supplied fields.</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class UserSettingService implements UserSettingOperations {

    private final UserSettingMapper userSettingMapper;
    private final CommittedCache<String, UserSettings> cache = new CommittedCache<>();

    @Override
    public UserSettings get(String userId) {
        if (userId == null || userId.isBlank()) throw BotException.invalid("Missing key: userId");
        return cache.get(userId, this::load);
    }

    @Override
    public void update(UserSettings changes) {
        if (changes == null) throw BotException.invalid("Missing key: setting");
        String userId = changes.userId();
        if (userId == null || userId.isBlank()) throw BotException.invalid("Missing key: userId");
        UserSetting row = UserSetting.builder()
                .userId(userId)
                .privateAiPrompt(changes.privateAiPrompt())
                .privateAiEffort(changes.privateAiEffort())
                .privateAiInjectionGuardEnabled(changes.privateAiInjectionGuardEnabled())
                .privateAiEpisodicMemoryEnabled(changes.privateAiEpisodicMemoryEnabled())
                .privateAiSemanticMemoryEnabled(changes.privateAiSemanticMemoryEnabled())
                .build();
        UserSetting existing = find(userId);
        if (existing == null) {
            userSettingMapper.insert(row);
            log.info("User setting created: {}", userId);
        } else {
            row.setId(existing.getId());
            if (userSettingMapper.updateById(row) == 0 && userSettingMapper.selectById(row.getId()) == null) {
                throw BotException.internal("User setting not found: " + userId);
            }
            log.info("User setting updated: {}", userId);
        }
        cache.invalidate(userId);
    }

    private UserSetting find(String userId) {
        return userSettingMapper.selectOne(Wrappers.lambdaQuery(UserSetting.class)
                .eq(UserSetting::getUserId, userId));
    }

    private UserSettings load(String userId) {
        UserSetting setting = find(userId);
        if (setting != null) return snapshot(setting);
        return UserSettings.builder(userId)
                .privateAiEffort(Effort.HIGH)
                .privateAiInjectionGuardEnabled(true)
                .privateAiEpisodicMemoryEnabled(false)
                .privateAiSemanticMemoryEnabled(false)
                .build();
    }

    private static UserSettings snapshot(UserSetting setting) {
        return UserSettings.builder(setting.getUserId())
                .privateAiPrompt(setting.getPrivateAiPrompt())
                .privateAiEffort(setting.getPrivateAiEffort())
                .privateAiInjectionGuardEnabled(setting.getPrivateAiInjectionGuardEnabled())
                .privateAiEpisodicMemoryEnabled(setting.getPrivateAiEpisodicMemoryEnabled())
                .privateAiSemanticMemoryEnabled(setting.getPrivateAiSemanticMemoryEnabled())
                .build();
    }
}
