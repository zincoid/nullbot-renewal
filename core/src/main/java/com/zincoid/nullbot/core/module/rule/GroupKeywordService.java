package com.zincoid.nullbot.core.module.rule;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.zincoid.nullbot.api.cmd.Cmd;
import com.zincoid.nullbot.api.exception.BotException;
import com.zincoid.nullbot.core.platform.persistence.mapper.GroupKeywordMapper;
import com.zincoid.nullbot.core.platform.persistence.po.GroupKeyword;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.SQLException;
import java.util.List;

/**
 * 按群管理关键词规则，所有操作均限定在指定群内。
 * <p>Scopes keyword lookups and changes to the specified group.</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class GroupKeywordService {

    public static final int MAX_KEYWORD_LENGTH = 128;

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
        requireGroupId(groupId);
        GroupKeyword rule = ruleValues(keyword, cmd, args);
        rule.setGroupId(groupId);
        rule.setEnabled(true);
        try {
            groupKeywordMapper.insert(rule);
        } catch (DataAccessException e) {
            throw writeFailure(keyword, e);
        }
        log.info("Keyword added: group={}, keyword={}", groupId, keyword);
        return rule;
    }

    @Transactional
    public GroupKeyword update(String groupId, Long id, String keyword, String cmd, List<String> args) {
        var key = ruleKey(groupId, id);
        GroupKeyword changes = ruleValues(keyword, cmd, args);
        try {
            if (groupKeywordMapper.update(changes, key) == 0) {
                throw BotException.notFound("Keyword not found: " + id);
            }
        } catch (DataAccessException e) {
            throw writeFailure(keyword, e);
        }
        log.info("Keyword updated: {}", id);
        return groupKeywordMapper.selectOne(key);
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
        requireGroupId(groupId);
        return groupKeywordMapper.selectList(Wrappers.lambdaQuery(GroupKeyword.class)
                .eq(GroupKeyword::getGroupId, groupId)
                .eq(enabledOnly, GroupKeyword::getEnabled, true)
                .orderByAsc(GroupKeyword::getId));
    }

    private static void requireGroupId(String groupId) {
        if (groupId == null || groupId.isBlank()) throw BotException.invalid("Missing key: groupId");
        if (groupId.length() > 64) throw BotException.invalid("groupId must not exceed 64 characters");
    }

    private static GroupKeyword ruleValues(String keyword, String cmd, List<String> args) {
        if (keyword == null || keyword.isBlank()) throw BotException.invalid("Missing key: keyword");
        if (keyword.length() > MAX_KEYWORD_LENGTH) {
            throw BotException.invalid("Keyword must not exceed " + MAX_KEYWORD_LENGTH + " characters");
        }
        List<String> values = args == null ? List.of() : args.stream().map(arg -> {
            if (arg == null || arg.isBlank()) throw BotException.invalid("Argument must not be blank");
            return arg.trim();
        }).toList();
        return GroupKeyword.builder()
                .keyword(keyword)
                .cmd(Cmd.requireName(cmd))
                .args(values)
                .build();
    }

    private static RuntimeException writeFailure(String keyword, DataAccessException cause) {
        // SQLite JDBC 将唯一键冲突与其他约束错误归为同一错误码，扩展码保留在消息前缀中。
        boolean sqliteUnique = cause.getMostSpecificCause() instanceof SQLException sql
                && sql.getMessage() != null
                && sql.getMessage().startsWith("[SQLITE_CONSTRAINT_UNIQUE]");
        if (cause instanceof DuplicateKeyException || sqliteUnique) {
            return BotException.conflict("Keyword exists: " + keyword, cause);
        }
        return cause;
    }

    private static LambdaQueryWrapper<GroupKeyword> ruleKey(String groupId, Long id) {
        requireGroupId(groupId);
        if (id == null) throw BotException.invalid("Missing key: id");
        return Wrappers.lambdaQuery(GroupKeyword.class)
                .eq(GroupKeyword::getGroupId, groupId)
                .eq(GroupKeyword::getId, id);
    }
}
