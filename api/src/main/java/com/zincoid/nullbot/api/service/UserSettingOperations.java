package com.zincoid.nullbot.api.service;

import com.zincoid.nullbot.api.exception.BotException;
import com.zincoid.nullbot.api.model.UserSettings;

/**
 * 读取与更新用户设置。
 * <p>Reads and updates user settings.</p>
 */
public interface UserSettingOperations {

    /**
     * 读取用户设置，缺失时返回临时默认值。
     * <p>Returns the user settings, using transient defaults when absent.</p>
     *
     * @param userId platform user ID
     * @return the current settings snapshot
     * @throws BotException if the user ID is blank or exceeds 64 UTF-16 code units
     */
    UserSettings get(String userId);

    /**
     * 仅更新非 null 字段，缺失时新建。空字符串可清除自定义提示词。
     * <p>Writes non-null fields, creating settings if absent. An empty string clears the prompt.</p>
     *
     * @param changes the user ID and the fields to change
     * @throws BotException if the settings are missing or the user ID is blank or exceeds 64 UTF-16 code units
     */
    void update(UserSettings changes);
}
