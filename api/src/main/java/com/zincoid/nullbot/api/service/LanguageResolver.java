package com.zincoid.nullbot.api.service;

import com.zincoid.nullbot.api.model.Language;

/**
 * 将全局和群语言设置解析为实际回复语言。
 * <p>Resolves global and group preferences to a concrete reply language.</p>
 */
public interface LanguageResolver {

    /**
     * 读取全局默认语言，配置无效时回退中文。
     * <p>Resolves the global default, falling back to Chinese for invalid values.</p>
     *
     * @return the default reply language
     */
    Language defaultLanguage();

    /**
     * 解析群语言，未指定或选择自动时使用全局默认值。
     * <p>Uses the global default when the group language is unset or automatic.</p>
     *
     * @param groupId the platform group id
     * @return the effective group language
     */
    Language group(String groupId);
}
