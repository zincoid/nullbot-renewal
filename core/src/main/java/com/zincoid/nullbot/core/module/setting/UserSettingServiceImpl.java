package com.zincoid.nullbot.core.module.setting;

import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.zincoid.nullbot.api.exception.BotException;
import com.zincoid.nullbot.api.model.Effort;
import com.zincoid.nullbot.api.model.UserSettings;
import com.zincoid.nullbot.core.platform.persistence.mapper.UserSettingMapper;
import com.zincoid.nullbot.core.platform.persistence.po.UserSetting;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * {@link UserSettingService} 的默认实现。
 * <p>Default implementation of {@link UserSettingService}.</p>
 */
@Slf4j
@Service
public class UserSettingServiceImpl extends ServiceImpl<UserSettingMapper, UserSetting>
        implements UserSettingService {

    private final Map<String, UserSettings> cache = new ConcurrentHashMap<>();

    // ════ Get ═════════════════════

    @Override
    public UserSettings get(String userId) {
        if (userId == null || userId.isBlank()) throw BotException.invalid("Missing key: userId");
        return cache.computeIfAbsent(userId, this::load);
    }

    // ════ Update ══════════════════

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
        UserSetting existing = lambdaQuery().eq(UserSetting::getUserId, userId).one();
        if (existing == null) {
            save(row);
            log.info("User setting created: {}", userId);
        } else {
            row.setId(existing.getId());
            updateById(row);
            log.info("User setting updated: {}", userId);
        }
        UserSetting stored = getById(row.getId());
        if (stored == null) throw BotException.internal("User setting not found: " + userId);
        cache.put(userId, snapshot(stored));
    }

    // ════ Helpers ═════════════════

    private UserSettings load(String userId) {
        UserSetting setting = lambdaQuery().eq(UserSetting::getUserId, userId).one();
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
