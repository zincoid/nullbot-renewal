package com.zincoid.nullbot.api.service;

import com.zincoid.nullbot.api.exception.BotException;
import com.zincoid.nullbot.api.model.GroupSettings;

/**
 * 读取与更新群设置。
 * <p>Reads and updates group settings.</p>
 */
public interface GroupSettingOperations {

    /**
     * 读取群设置，缺失时返回默认快照，不写入数据库。
     * <p>Returns the stored group settings or an unsaved snapshot of the defaults.</p>
     *
     * @param groupId the platform group id
     * @return the current settings snapshot
     * @throws BotException if the group id is blank or exceeds 64 UTF-16 code units
     */
    GroupSettings get(String groupId);

    /**
     * 仅更新非 null 字段，首次偏离默认值时建行。传入空字符串可清除提示词。
     * <p>Updates non-null fields and creates a row only for a change from the defaults.
     * An empty string clears the prompt.</p>
     *
     * @param changes the group id and the fields to change
     * @throws BotException if the settings are missing, the group id is blank or exceeds 64 UTF-16 code units,
     *                      a limit is out of range, or the auto-chat probability is outside [0, 1] or non-finite
     */
    void update(GroupSettings changes);
}
