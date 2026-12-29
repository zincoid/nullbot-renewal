package com.zincoid.nullbot.core.module.config;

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
import org.springframework.transaction.annotation.Transactional;

import static java.util.Objects.requireNonNullElse;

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
        requireUserId(userId);
        return cache.get(userId, this::load);
    }

    @Override
    @Transactional
    public void update(UserSettings changes) {
        if (changes == null) throw BotException.invalid("Missing key: setting");
        String userId = changes.userId();
        requireUserId(userId);

        UserSettings empty = UserSettings.builder(userId).build();
        if (changes.equals(empty)) return;
        if (userSettingMapper.selectById(userId) == null) {
            if (withDefaults(changes).equals(withDefaults(empty))) return;
            // 并发建行只补主键，后续更新只写本次明确传入的字段。
            userSettingMapper.insertIfAbsent(userId);
        }

        UserSetting row = UserSetting.builder()
                .userId(userId)
                .privateAiPrompt(changes.privateAiPrompt())
                .privateAiEffort(changes.privateAiEffort())
                .privateAiInjectionGuardEnabled(changes.privateAiInjectionGuardEnabled())
                .privateAiEpisodicMemoryEnabled(changes.privateAiEpisodicMemoryEnabled())
                .privateAiSemanticMemoryEnabled(changes.privateAiSemanticMemoryEnabled())
                .build();
        userSettingMapper.updateById(row);
        cache.invalidate(userId);
        log.info("User setting updated: {}", userId);
    }

    private UserSettings load(String userId) {
        UserSetting setting = userSettingMapper.selectById(userId);
        return setting == null ? withDefaults(UserSettings.builder(userId).build()) : snapshot(setting);
    }

    private static UserSettings withDefaults(UserSettings values) {
        String prompt = values.privateAiPrompt();
        return UserSettings.builder(values.userId())
                .privateAiPrompt(prompt == null || prompt.isBlank() ? null : prompt)
                .privateAiEffort(requireNonNullElse(values.privateAiEffort(), Effort.HIGH))
                .privateAiInjectionGuardEnabled(requireNonNullElse(values.privateAiInjectionGuardEnabled(), true))
                .privateAiEpisodicMemoryEnabled(requireNonNullElse(values.privateAiEpisodicMemoryEnabled(), false))
                .privateAiSemanticMemoryEnabled(requireNonNullElse(values.privateAiSemanticMemoryEnabled(), false))
                .build();
    }

    private static void requireUserId(String userId) {
        if (userId == null || userId.isBlank()) throw BotException.invalid("Missing key: userId");
        if (userId.length() > 64) throw BotException.invalid("userId must not exceed 64 characters");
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
