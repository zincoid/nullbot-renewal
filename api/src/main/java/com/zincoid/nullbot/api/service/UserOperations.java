package com.zincoid.nullbot.api.service;

import com.zincoid.nullbot.api.exception.BotException;
import com.zincoid.nullbot.api.model.Access;
import com.zincoid.nullbot.api.model.PageView;
import com.zincoid.nullbot.api.model.UserView;

import java.util.Collection;
import java.util.List;

/**
 * 查询与管理宿主保存的用户记录及权限。
 * <p>Looks up and manages user records and permissions stored by the host.</p>
 */
public interface UserOperations {

    // ════ Query ═══════════════════

    /**
     * 按平台 ID 查找用户记录。
     * <p>Finds a user by platform id.</p>
     *
     * @param id the platform user id
     * @return the user record, or null if absent
     */
    UserView find(String id);

    /**
     * 批量查询已有的用户记录，忽略不存在的 ID。
     * <p>Finds existing user records, skipping unknown ids.</p>
     *
     * @param ids the platform user ids
     * @return the matching records in no particular order
     */
    List<UserView> findAll(Collection<String> ids);

    /**
     * 按关键词分页查询用户。
     * <p>Pages users by keyword.</p>
     *
     * @param keyword the optional keyword to match against the id or name
     * @param page    the one-based page number
     * @param size    the page size, clamped to 1..100
     * @return the user page
     */
    PageView<UserView> page(String keyword, long page, long size);

    // ════ Records ═════════════════

    /**
     * 新用户登记为 NORMAL，私聊指令和 AI 默认关闭。重复登记仅刷新名称。
     * <p>Registers a user at NORMAL with private commands and AI disabled. A repeat updates only the name.</p>
     *
     * @param id   the platform user id, up to 64 UTF-16 code units
     * @param name the current nickname, up to 256 UTF-16 code units
     * @throws BotException if either input is blank or exceeds its limit
     */
    void register(String id, String name);

    /**
     * 修改用户名称。
     * <p>Renames the user.</p>
     *
     * @param id   the platform user id, up to 64 UTF-16 code units
     * @param name the new nickname, up to 256 UTF-16 code units
     * @throws BotException if the name is null, a limit is exceeded or the record does not exist
     */
    void update(String id, String name);

    /**
     * 移除用户登记及其权限和封禁，保留设置、规则、历史和用量。
     * <p>Removes the user registration, permissions and bans. Settings, rules, history and usage are retained.</p>
     *
     * @param id the platform user id
     * @throws BotException if the record does not exist
     */
    void delete(String id);

    // ════ Permissions ═════════════

    /**
     * 返回用户的限权等级。
     * <p>Returns the access level of the user.</p>
     *
     * @param id the platform user id
     * @return the access level
     * @throws BotException if the record does not exist
     */
    Access getAccess(String id);

    /**
     * 判断用户是否已被封禁，用户记录不存在时返回 false。
     * <p>Checks for a ban, treating missing records as unbanned.</p>
     *
     * @param id the platform user id
     * @return true when the user is banned
     */
    boolean isBanned(String id);

    /**
     * 返回用户是否允许私聊指令，未设置时视为不允许。
     * <p>Returns whether private commands are enabled for the user, treating unset as disabled.</p>
     *
     * @param id the platform user id
     * @return true when private commands are enabled
     */
    boolean isPrivateCmdEnabled(String id);

    /**
     * 返回用户是否允许私聊 AI 对话，未设置时视为不允许。
     * <p>Returns whether private AI chat is enabled for the user, treating unset as disabled.</p>
     *
     * @param id the platform user id
     * @return true when private AI chat is enabled
     */
    boolean isPrivateAiChatEnabled(String id);

    /**
     * 更新用户的限权等级和私聊开关，保留未指定的开关状态。
     * <p>Updates the user's access level and any supplied private chat permissions.</p>
     *
     * @param id                   the platform user id
     * @param access               the required access level
     * @param privateCmdEnabled    whether to enable private commands, or null to keep the current setting
     * @param privateAiChatEnabled whether to enable private AI chat, or null to keep the current setting
     * @return the updated user
     * @throws BotException if the access level is missing or the record does not exist
     */
    UserView updatePermissions(
            String id, Access access, Boolean privateCmdEnabled, Boolean privateAiChatEnabled);
}
