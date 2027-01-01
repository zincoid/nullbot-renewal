package com.zincoid.nullbot.api.service;

import com.zincoid.nullbot.api.exception.BotException;
import com.zincoid.nullbot.api.model.UserSettings;

/**
 * 读取与更新用户设置。
 * <p>Reads and updates user settings.</p>
 */
public interface UserSettingOperations {

    /**
     * 读取用户设置，缺失时返回默认快照，不写入数据库。
     * <p>Returns the stored user settings or an unsaved snapshot of the defaults.</p>
     *
     * @param userId the platform user id
     * @return the current settings snapshot
     * @throws BotException if the user id is blank or exceeds 64 UTF-16 code units
     */
    UserSettings get(String userId);

    /**
     * 仅更新非 null 字段，首次偏离默认值时建行。传入空字符串可清除提示词。
     * <p>Updates non-null fields and creates a row only for a change from the defaults.
     * An empty string clears the prompt.</p>
     *
     * @param changes the user id and the fields to change
     * @throws BotException if the settings are missing or the user id is blank or exceeds 64 UTF-16 code units
     */
    void update(UserSettings changes);
}
