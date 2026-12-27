package com.zincoid.nullbot.core.module.setting;

import com.zincoid.nullbot.core.platform.persistence.po.GroupKeyword;

import java.util.List;

/**
 * 按群管理关键词规则，所有操作均限定在指定群内。
 * <p>Scopes keyword lookups and changes to the specified group.</p>
 */
public interface GroupKeywordService {

    // ════ List ════════════════════

    /**
     * 读取群内启用的关键词规则。
     * <p>Returns the enabled keyword rules of the group.</p>
     *
     * @param groupId platform group id
     * @return the enabled rules, oldest first
     */
    List<GroupKeyword> listEnabled(String groupId);

    /**
     * 读取群内全部关键词规则。
     * <p>Returns all keyword rules of the group.</p>
     *
     * @param groupId platform group id
     * @return all rules, oldest first
     */
    List<GroupKeyword> listAll(String groupId);

    // ════ Add ═════════════════════

    /**
     * 添加一条启用的关键词规则。
     * <p>Adds an enabled keyword rule.</p>
     *
     * @param groupId platform group id
     * @param keyword keyword to match, must not be blank
     * @param cmd     command name to dispatch, must not be blank
     * @param args    command arguments, may be empty
     * @return the persisted rule
     */
    GroupKeyword add(String groupId, String keyword, String cmd, List<String> args);

    // ════ Update ══════════════════

    /**
     * 修改关键词规则。
     * <p>Updates a keyword rule.</p>
     *
     * @param groupId platform group id
     * @param id      rule id
     * @param keyword new keyword to match, must not be blank
     * @param cmd     new command name to dispatch, must not be blank
     * @param args    new command arguments, may be empty
     * @return the updated rule
     */
    GroupKeyword update(String groupId, Long id, String keyword, String cmd, List<String> args);

    // ════ Delete ══════════════════

    /**
     * 删除关键词规则。
     * <p>Deletes a keyword rule.</p>
     *
     * @param groupId platform group id
     * @param id      rule id
     */
    void delete(String groupId, Long id);

    // ════ Enabled ═════════════════

    /**
     * 变更一条群关键词规则的启用状态。
     * <p>Enables or disables a keyword rule in the specified group.</p>
     *
     * @param groupId platform group id
     * @param id      rule id
     * @param enabled whether to match the rule
     */
    void setEnabled(String groupId, Long id, boolean enabled);
}
