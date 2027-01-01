package com.zincoid.nullbot.api.service;

import com.zincoid.nullbot.api.exception.BotException;
import com.zincoid.nullbot.api.model.Access;
import com.zincoid.nullbot.api.model.GroupView;
import com.zincoid.nullbot.api.model.PageView;

import java.util.Collection;
import java.util.List;

/**
 * 查询与管理宿主保存的群记录及权限。
 * <p>Looks up and manages group records and permissions stored by the host.</p>
 */
public interface GroupOperations {

    // ════ Query ═══════════════════

    /**
     * 按平台 ID 查找群记录。
     * <p>Finds a group by platform id.</p>
     *
     * @param id the platform group id
     * @return the group record, or null if absent
     */
    GroupView find(String id);

    /**
     * 批量查询已有的群记录，忽略不存在的 ID。
     * <p>Finds existing group records, skipping unknown ids.</p>
     *
     * @param ids the platform group ids
     * @return the matching records in no particular order
     */
    List<GroupView> findAll(Collection<String> ids);

    /**
     * 按关键词分页查询群。
     * <p>Pages groups by keyword.</p>
     *
     * @param keyword the optional keyword to match against the id or name
     * @param page    the one-based page number
     * @param size    the page size, clamped to 1..100
     * @return the group page
     */
    PageView<GroupView> page(String keyword, long page, long size);

    // ════ Records ═════════════════

    /**
     * 新群登记为 NORMAL，群聊指令和 AI 默认关闭。重复登记仅刷新名称。
     * <p>Registers a group at NORMAL with group commands and AI disabled. A repeat updates only the name.</p>
     *
     * @param id   the platform group id, up to 64 UTF-16 code units
     * @param name the current group name, up to 256 UTF-16 code units
     * @throws BotException if either input is blank or exceeds its limit
     */
    void register(String id, String name);

    /**
     * 修改群名称。
     * <p>Renames the group.</p>
     *
     * @param id   the platform group id, up to 64 UTF-16 code units
     * @param name the new group name, up to 256 UTF-16 code units
     * @throws BotException if the name is blank, a limit is exceeded or the record does not exist
     */
    void update(String id, String name);

    /**
     * 移除群登记及其权限和封禁，保留设置、规则、历史和用量。
     * <p>Removes the group registration, permissions and bans. Settings, rules, history and usage are retained.</p>
     *
     * @param id the platform group id
     * @throws BotException if the record does not exist
     */
    void delete(String id);

    // ════ Permissions ═════════════

    /**
     * 返回群的限权等级。
     * <p>Returns the access level of the group.</p>
     *
     * @param id the platform group id
     * @return the access level
     * @throws BotException if the record does not exist
     */
    Access getAccess(String id);

    /**
     * 判断群是否已被封禁，群记录不存在时返回 false。
     * <p>Checks for a ban, treating missing records as unbanned.</p>
     *
     * @param id the platform group id
     * @return true when the group is banned
     */
    boolean isBanned(String id);

    /**
     * 判断群是否已开启指令，未登记时返回 false。
     * <p>Returns whether group commands are enabled, or false if the group is unregistered.</p>
     *
     * @param id the platform group id
     * @return true when commands are enabled
     */
    boolean isCmdEnabled(String id);

    /**
     * 判断群是否已开启 AI 对话，未登记时返回 false。
     * <p>Returns whether group AI chat is enabled, or false if the group is unregistered.</p>
     *
     * @param id the platform group id
     * @return true when AI chat is enabled
     */
    boolean isAiChatEnabled(String id);

    /**
     * 更新群的限权等级和开关，保留未指定的开关状态。
     * <p>Updates the group's access level and any supplied chat permissions.</p>
     *
     * @param id            the platform group id
     * @param access        the required access level
     * @param cmdEnabled    whether to enable commands, or null to keep the current setting
     * @param aiChatEnabled whether to enable AI chat, or null to keep the current setting
     * @return the updated group
     * @throws BotException if the access level is missing or the record does not exist
     */
    GroupView updatePermissions(
            String id, Access access, Boolean cmdEnabled, Boolean aiChatEnabled);
}
