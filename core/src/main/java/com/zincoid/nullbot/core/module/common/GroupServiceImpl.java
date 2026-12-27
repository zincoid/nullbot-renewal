package com.zincoid.nullbot.core.module.common;

import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.zincoid.nullbot.api.exception.BotException;
import com.zincoid.nullbot.api.model.Access;
import com.zincoid.nullbot.api.model.GroupView;
import com.zincoid.nullbot.api.model.PageView;
import com.zincoid.nullbot.core.platform.persistence.PageUtils;
import com.zincoid.nullbot.core.platform.persistence.mapper.GroupMapper;
import com.zincoid.nullbot.core.platform.persistence.po.Group;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.Collection;
import java.util.List;

/**
 * {@link GroupService} 的默认实现。
 * <p>Default implementation of {@link GroupService}.</p>
 */
@Slf4j
@Service
public class GroupServiceImpl extends ServiceImpl<GroupMapper, Group> implements GroupService {

    // ════ Query ═══════════════════

    @Override
    public GroupView find(String id) {
        Group group = getById(id);
        return group == null ? null : view(group);
    }

    @Override
    public List<GroupView> findAll(Collection<String> ids) {
        if (ids.isEmpty()) return List.of();
        return listByIds(ids).stream().map(GroupServiceImpl::view).toList();
    }

    @Override
    public PageView<GroupView> page(String keyword, long page, long size) {
        String key = keyword == null || keyword.isBlank() ? null : keyword.trim();
        var result = lambdaQuery()
                .and(key != null, q -> q.like(Group::getId, key).or().like(Group::getName, key))
                .orderByAsc(Group::getId)
                .page(PageUtils.of(page, size));
        return PageUtils.view(result, GroupServiceImpl::view);
    }

    // ════ Records ═════════════════

    @Override
    public void register(String id, String name) {
        if (id == null || id.isBlank()) throw BotException.invalid("Missing key: id");
        if (name == null || name.isBlank()) throw BotException.invalid("Missing key: name");
        Group group = getById(id);
        if (group == null) {
            group = new Group(id, name);
            save(group);
            log.info("Group registered: {}", id);
        } else if (!name.equals(group.getName())) {
            lambdaUpdate()
                    .eq(Group::getId, id)
                    .set(Group::getName, name)
                    .update();
        }
    }

    @Override
    public void update(String id, String name) {
        if (name == null || name.isBlank()) throw BotException.invalid("Missing name: " + id);
        boolean updated = lambdaUpdate()
                .eq(Group::getId, id)
                .set(Group::getName, name)
                .update();
        if (!updated) throw BotException.notFound("Group not found: " + id);
    }

    @Override
    public void delete(String id) {
        if (!removeById(id)) throw BotException.notFound("Group not found: " + id);
        log.info("Group deleted: {}", id);
    }

    // ════ Permissions ═════════════

    @Override
    public Access getAccess(String id) {
        Group group = getById(id);
        if (group == null) throw BotException.notFound("Group not found: " + id);
        return group.getAccess();
    }

    @Override
    public boolean isBanned(String id) {
        if (id == null || id.isBlank()) return false;
        Group group = getById(id);
        return group != null && group.getAccess() == Access.BANNED;
    }

    @Override
    public boolean isCmdEnabled(String id) {
        if (id == null || id.isBlank()) return true;
        Group group = getById(id);
        return group == null || !Boolean.FALSE.equals(group.getCmdEnabled());
    }

    @Override
    public boolean isAiChatEnabled(String id) {
        if (id == null || id.isBlank()) return true;
        Group group = getById(id);
        return group == null || !Boolean.FALSE.equals(group.getAiChatEnabled());
    }

    @Override
    public GroupView updatePermissions(
            String id, Access access, Boolean cmdEnabled, Boolean aiChatEnabled) {
        if (access == null) throw BotException.invalid("Missing key: access");
        lambdaUpdate()
                .eq(Group::getId, id)
                .set(Group::getAccess, access)
                .set(cmdEnabled != null, Group::getCmdEnabled, cmdEnabled)
                .set(aiChatEnabled != null, Group::getAiChatEnabled, aiChatEnabled)
                .update();
        Group group = getById(id);
        if (group == null) throw BotException.notFound("Group not found: " + id);
        return view(group);
    }

    private static GroupView view(Group group) {
        return new GroupView(group.getId(), group.getName(), group.getAccess(),
                !Boolean.FALSE.equals(group.getCmdEnabled()),
                !Boolean.FALSE.equals(group.getAiChatEnabled()));
    }
}
