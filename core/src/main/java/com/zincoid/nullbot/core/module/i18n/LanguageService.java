package com.zincoid.nullbot.core.module.i18n;

import com.zincoid.nullbot.api.model.Language;
import com.zincoid.nullbot.api.service.LanguageResolver;
import com.zincoid.nullbot.core.module.config.ConfigKey;
import com.zincoid.nullbot.core.module.config.ConfigService;
import com.zincoid.nullbot.core.module.config.GroupSettingService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * 语言解析服务：按群设置解析具体语言，未覆盖时回退全局默认。
 * <p>Language resolver: resolves the concrete language per group, falling back to the global default.</p>
 */
@Service
@RequiredArgsConstructor
public class LanguageService implements LanguageResolver {

    private final GroupSettingService groupSettingService;
    private final ConfigService configService;

    @Override
    public Language defaultLanguage() {
        Language language = Language.fromLabel(configService.getString(ConfigKey.DEFAULT_LANGUAGE));
        return language == Language.EN ? Language.EN : Language.ZH;
    }

    @Override
    public Language group(String groupId) {
        Language language = groupSettingService.get(groupId).language();
        return language == null || language == Language.AUTO
                ? defaultLanguage()
                : language;
    }
}
