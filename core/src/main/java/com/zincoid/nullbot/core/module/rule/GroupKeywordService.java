package com.zincoid.nullbot.core.module.rule;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.zincoid.nullbot.api.exception.BotException;
import com.zincoid.nullbot.core.platform.persistence.mapper.GroupKeywordMapper;
import com.zincoid.nullbot.core.platform.persistence.po.GroupKeyword;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 按群管理关键词规则，所有操作均限定在指定群内。
 * <p>Scopes keyword lookups and changes to the specified group.</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class GroupKeywordService {

    private final GroupKeywordMapper groupKeywordMapper;

    /**
     * 读取群内启用的关键词规则。
     * <p>Returns the enabled keyword rules of the group.</p>
     *
     * @param groupId platform group id
     * @return the enabled rules, oldest first
     */
    public List<GroupKeyword> listEnabled(String groupId) {
        return list(groupId, true);
    }

    /**
     * 读取群内全部关键词规则。
     * <p>Returns all keyword rules of the group.</p>
     *
     * @param groupId platform group id
     * @return all rules, oldest first
     */
    public List<GroupKeyword> listAll(String groupId) {
        return list(groupId, false);
    }

    public GroupKeyword add(String groupId, String keyword, String cmd, List<String> args) {
        validateRule(groupId, null, keyword, cmd);
        GroupKeyword rule = GroupKeyword.builder()
                .groupId(groupId)
                .keyword(keyword)
                .cmd(cmd)
                .args(args == null || args.isEmpty() ? null : args)
                .enabled(true)
                .build();
        groupKeywordMapper.insert(rule);
        log.info("Keyword added: group={}, keyword={}", groupId, keyword);
        return rule;
    }

    public GroupKeyword update(String groupId, Long id, String keyword, String cmd, List<String> args) {
        GroupKeyword rule = groupKeywordMapper.selectOne(ruleKey(groupId, id));
        if (rule == null) throw BotException.notFound("Keyword not found: " + id);
        validateRule(groupId, id, keyword, cmd);
        List<String> normalizedArgs = args == null || args.isEmpty() ? List.of() : args;
        GroupKeyword update = GroupKeyword.builder()
                .keyword(keyword)
                .cmd(cmd)
                .args(normalizedArgs)
                .build();
        int updated = groupKeywordMapper.update(update, ruleKey(groupId, id));
        if (updated == 0) throw BotException.notFound("Keyword not found: " + id);
        rule.setKeyword(keyword);
        rule.setCmd(cmd);
        rule.setArgs(normalizedArgs);
        log.info("Keyword updated: {}", id);
        return rule;
    }

    public void delete(String groupId, Long id) {
        if (groupKeywordMapper.delete(ruleKey(groupId, id)) == 0) {
            throw BotException.notFound("Keyword not found: " + id);
        }
        log.info("Keyword deleted: {}", id);
    }

    public void setEnabled(String groupId, Long id, boolean enabled) {
        GroupKeyword change = GroupKeyword.builder().enabled(enabled).build();
        int updated = groupKeywordMapper.update(change, ruleKey(groupId, id));
        if (updated == 0) throw BotException.notFound("Keyword not found: " + id);
        log.info("Keyword {}: {}", enabled ? "enabled" : "disabled", id);
    }

    private List<GroupKeyword> list(String groupId, boolean enabledOnly) {
        if (groupId == null || groupId.isBlank()) throw BotException.invalid("Missing key: groupId");
        return groupKeywordMapper.selectList(Wrappers.lambdaQuery(GroupKeyword.class)
                .eq(GroupKeyword::getGroupId, groupId)
                .eq(enabledOnly, GroupKeyword::getEnabled, true)
                .orderByAsc(GroupKeyword::getId));
    }

    private void validateRule(String groupId, Long id, String keyword, String cmd) {
        if (groupId == null || groupId.isBlank()) throw BotException.invalid("Missing key: groupId");
        if (keyword == null || keyword.isBlank()) throw BotException.invalid("Missing key: keyword");
        if (cmd == null || cmd.isBlank()) throw BotException.invalid("Missing key: cmd");
        boolean exists = groupKeywordMapper.exists(Wrappers.lambdaQuery(GroupKeyword.class)
                .eq(GroupKeyword::getGroupId, groupId)
                .eq(GroupKeyword::getKeyword, keyword)
                .ne(id != null, GroupKeyword::getId, id));
        if (exists) throw BotException.conflict("Keyword exists: " + keyword);
    }

    private static LambdaQueryWrapper<GroupKeyword> ruleKey(String groupId, Long id) {
        if (groupId == null || groupId.isBlank()) throw BotException.invalid("Missing key: groupId");
        if (id == null) throw BotException.invalid("Missing key: id");
        return Wrappers.lambdaQuery(GroupKeyword.class)
                .eq(GroupKeyword::getGroupId, groupId)
                .eq(GroupKeyword::getId, id);
    }
}
