package com.zincoid.nullbot.core.module.setting;

import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.zincoid.nullbot.core.platform.exception.BotException;
import com.zincoid.nullbot.core.platform.persistence.mapper.GroupKeywordMapper;
import com.zincoid.nullbot.core.platform.persistence.po.GroupKeyword;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * {@link GroupKeywordService} 的默认实现。
 * <p>Default implementation of {@link GroupKeywordService}.</p>
 */
@Slf4j
@Service
public class GroupKeywordServiceImpl extends ServiceImpl<GroupKeywordMapper, GroupKeyword> implements GroupKeywordService {

    // ════ List ════════════════════

    @Override
    public List<GroupKeyword> listEnabled(String groupId) {
        if (groupId == null || groupId.isBlank()) throw BotException.invalid("Missing key: groupId");
        return lambdaQuery()
                .eq(GroupKeyword::getGroupId, groupId)
                .eq(GroupKeyword::getEnabled, true)
                .orderByAsc(GroupKeyword::getId)
                .list();
    }

    @Override
    public List<GroupKeyword> listAll(String groupId) {
        if (groupId == null || groupId.isBlank()) throw BotException.invalid("Missing key: groupId");
        return lambdaQuery()
                .eq(GroupKeyword::getGroupId, groupId)
                .orderByAsc(GroupKeyword::getId)
                .list();
    }

    // ════ Add ═════════════════════

    @Override
    public GroupKeyword add(String groupId, String keyword, String cmd, List<String> args) {
        validateRule(groupId, null, keyword, cmd);
        GroupKeyword rule = GroupKeyword.builder()
                .groupId(groupId)
                .keyword(keyword)
                .cmd(cmd)
                .args(args == null || args.isEmpty() ? null : args)
                .enabled(true)
                .build();
        save(rule);
        log.info("Keyword added: group={}, keyword={}", groupId, keyword);
        return rule;
    }

    // ════ Update ══════════════════

    @Override
    public GroupKeyword update(String groupId, Long id, String keyword, String cmd, List<String> args) {
        requireKey(groupId, id);
        GroupKeyword rule = lambdaQuery()
                .eq(GroupKeyword::getGroupId, groupId)
                .eq(GroupKeyword::getId, id)
                .one();
        if (rule == null) throw BotException.notFound("Keyword not found: " + id);
        validateRule(groupId, id, keyword, cmd);
        List<String> normalizedArgs = args == null || args.isEmpty() ? List.of() : args;
        GroupKeyword update = GroupKeyword.builder()
                .keyword(keyword)
                .cmd(cmd)
                .args(normalizedArgs)
                .build();
        boolean updated = lambdaUpdate()
                .eq(GroupKeyword::getGroupId, groupId)
                .eq(GroupKeyword::getId, id)
                .update(update);
        if (!updated) throw BotException.notFound("Keyword not found: " + id);
        rule.setKeyword(keyword);
        rule.setCmd(cmd);
        rule.setArgs(normalizedArgs);
        log.info("Keyword updated: {}", id);
        return rule;
    }

    // ════ Delete ══════════════════

    @Override
    public void delete(String groupId, Long id) {
        requireKey(groupId, id);
        boolean removed = lambdaUpdate()
                .eq(GroupKeyword::getGroupId, groupId)
                .eq(GroupKeyword::getId, id)
                .remove();
        if (!removed) throw BotException.notFound("Keyword not found: " + id);
        log.info("Keyword deleted: {}", id);
    }

    // ════ Enable ══════════════════

    @Override
    public void setEnabled(String groupId, Long id, boolean enabled) {
        requireKey(groupId, id);
        boolean updated = lambdaUpdate()
                .eq(GroupKeyword::getGroupId, groupId)
                .eq(GroupKeyword::getId, id)
                .set(GroupKeyword::getEnabled, enabled)
                .update();
        if (!updated) throw BotException.notFound("Keyword not found: " + id);
        log.info("Keyword {}: {}", enabled ? "enabled" : "disabled", id);
    }

    // ════ Helpers ═════════════════

    private void validateRule(String groupId, Long id, String keyword, String cmd) {
        if (groupId == null || groupId.isBlank()) throw BotException.invalid("Missing key: groupId");
        if (keyword == null || keyword.isBlank()) throw BotException.invalid("Missing key: keyword");
        if (cmd == null || cmd.isBlank()) throw BotException.invalid("Missing key: cmd");
        boolean exists = lambdaQuery()
                .eq(GroupKeyword::getGroupId, groupId)
                .eq(GroupKeyword::getKeyword, keyword)
                .ne(id != null, GroupKeyword::getId, id)
                .exists();
        if (exists) throw BotException.conflict("Keyword exists: " + keyword);
    }

    private static void requireKey(String groupId, Long id) {
        if (groupId == null || groupId.isBlank()) throw BotException.invalid("Missing key: groupId");
        if (id == null) throw BotException.invalid("Missing key: id");
    }
}
