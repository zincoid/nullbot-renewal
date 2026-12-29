package com.zincoid.nullbot.api.service;

import com.zincoid.nullbot.api.exception.BotException;
import com.zincoid.nullbot.api.model.GroupSettings;

/**
 * 读取与更新群设置。
 * <p>Reads and updates group settings.</p>
 */
public interface GroupSettingOperations {

    /**
     * 读取群设置，缺失时创建并保存默认设置。
     * <p>Returns the group settings, persisting defaults on first read.</p>
     *
     * @param groupId platform group ID
     * @return the current settings snapshot
     * @throws BotException if the group ID is blank or exceeds 64 UTF-16 code units
     */
    GroupSettings get(String groupId);

    /**
     * 仅更新非 null 字段，缺失时新建。空字符串可清除自定义提示词。
     * <p>Writes non-null fields, creating settings if absent. An empty string clears the prompt.</p>
     *
     * @param changes the group ID and the fields to change
     * @throws BotException if the settings are missing, the group ID is blank or exceeds 64 UTF-16 code units,
     *                      a limit is out of range, or the auto-chat probability is outside [0, 1] or non-finite
     */
    void update(GroupSettings changes);
}
