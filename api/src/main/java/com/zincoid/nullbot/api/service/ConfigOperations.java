package com.zincoid.nullbot.api.service;

import com.zincoid.nullbot.api.exception.BotException;
import com.zincoid.nullbot.api.model.ConfigInfo;

/**
 * 按键访问宿主配置，键名不区分大小写，未知键会抛出 {@link BotException}。
 * <p>Accesses host configuration by case-insensitive key. Unknown keys raise {@link BotException}.</p>
 */
public interface ConfigOperations {

    /**
     * 查询配置的原始存储值。
     * <p>Looks up the raw entry without applying its default.</p>
     *
     * @param key the configuration key
     * @return the stored entry, or null when no record exists
     */
    ConfigInfo get(String key);

    /**
     * 读取生效值，记录缺失或值为 null 时使用默认值。
     * <p>Returns the default when the record or its value is missing.</p>
     *
     * @param key the configuration key
     * @return the effective value
     */
    String getString(String key);

    /**
     * 将生效值解析为整数。
     * <p>Parses the effective value as an integer.</p>
     *
     * @param key the configuration key
     * @return the parsed integer
     * @throws BotException if the value is not an integer
     */
    int getInt(String key);

    /**
     * 校验并更新已有配置，传入 null 恢复默认值。
     * <p>Validates and updates an existing entry. A null value restores the default.</p>
     *
     * @param key   the configuration key
     * @param value the new value, or null to clear the stored value
     * @throws BotException if the entry is missing or the value is invalid
     */
    void update(String key, String value);

    /**
     * 删除存储记录，后续读取生效值时回退到默认值。
     * <p>Deletes the stored entry so subsequent reads use the default.</p>
     *
     * @param key the configuration key
     * @throws BotException if the entry is missing
     */
    void delete(String key);
}
