package com.zincoid.nullbot.core.module.identity;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.zincoid.nullbot.api.exception.BotException;
import com.zincoid.nullbot.api.model.Access;
import com.zincoid.nullbot.api.model.GroupView;
import com.zincoid.nullbot.api.model.PageView;
import com.zincoid.nullbot.api.service.GroupOperations;
import com.zincoid.nullbot.core.platform.persistence.PageUtils;
import com.zincoid.nullbot.core.platform.persistence.mapper.GroupMapper;
import com.zincoid.nullbot.core.platform.persistence.po.Group;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.Collection;
import java.util.List;

/**
 * 管理群身份、权限和群聊开关。
 * <p>Manages group identities, permissions and group chat preferences.</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class GroupService implements GroupOperations {

    private final GroupMapper groupMapper;

    // ════ Query ═══════════════════

    @Override
    public GroupView find(String id) {
        Group group = groupMapper.selectById(id);
        return group == null ? null : view(group);
    }

    @Override
    public List<GroupView> findAll(Collection<String> ids) {
        if (ids.isEmpty()) return List.of();
        return groupMapper.selectByIds(ids).stream().map(GroupService::view).toList();
    }

    @Override
    public PageView<GroupView> page(String keyword, long page, long size) {
        String key = keyword == null || keyword.isBlank() ? null : keyword.trim();
        var query = Wrappers.lambdaQuery(Group.class)
                .and(key != null, q -> q.like(Group::getId, key).or().like(Group::getName, key))
                .orderByAsc(Group::getId);
        var result = groupMapper.selectPage(PageUtils.of(page, size), query);
        return PageUtils.view(result, GroupService::view);
    }

    // ════ Records ═════════════════

    @Override
    public void register(String id, String name) {
        if (id == null || id.isBlank()) throw BotException.invalid("Missing key: id");
        if (name == null || name.isBlank()) throw BotException.invalid("Missing key: name");
        Group group = groupMapper.selectById(id);
        if (group == null) {
            groupMapper.insert(new Group(id, name));
            log.info("Group registered: {}", id);
        } else if (!name.equals(group.getName())) {
            groupMapper.update(Wrappers.lambdaUpdate(Group.class)
                    .eq(Group::getId, id)
                    .set(Group::getName, name));
        }
    }

    @Override
    public void update(String id, String name) {
        if (name == null || name.isBlank()) throw BotException.invalid("Missing name: " + id);
        int updated = groupMapper.update(Wrappers.lambdaUpdate(Group.class)
                .eq(Group::getId, id)
                .set(Group::getName, name));
        if (updated == 0) throw BotException.notFound("Group not found: " + id);
    }

    @Override
    public void delete(String id) {
        if (groupMapper.deleteById(id) == 0) throw BotException.notFound("Group not found: " + id);
        log.info("Group deleted: {}", id);
    }

    // ════ Permissions ═════════════

    @Override
    public Access getAccess(String id) {
        Group group = groupMapper.selectById(id);
        if (group == null) throw BotException.notFound("Group not found: " + id);
        return group.getAccess();
    }

    @Override
    public boolean isBanned(String id) {
        if (id == null || id.isBlank()) return false;
        Group group = groupMapper.selectById(id);
        return group != null && group.getAccess() == Access.BANNED;
    }

    @Override
    public boolean isCmdEnabled(String id) {
        if (id == null || id.isBlank()) return true;
        Group group = groupMapper.selectById(id);
        return group == null || !Boolean.FALSE.equals(group.getCmdEnabled());
    }

    @Override
    public boolean isAiChatEnabled(String id) {
        if (id == null || id.isBlank()) return true;
        Group group = groupMapper.selectById(id);
        return group == null || !Boolean.FALSE.equals(group.getAiChatEnabled());
    }

    @Override
    public GroupView updatePermissions(
            String id, Access access, Boolean cmdEnabled, Boolean aiChatEnabled) {
        if (access == null) throw BotException.invalid("Missing key: access");
        groupMapper.update(Wrappers.lambdaUpdate(Group.class)
                .eq(Group::getId, id)
                .set(Group::getAccess, access)
                .set(cmdEnabled != null, Group::getCmdEnabled, cmdEnabled)
                .set(aiChatEnabled != null, Group::getAiChatEnabled, aiChatEnabled));
        Group group = groupMapper.selectById(id);
        if (group == null) throw BotException.notFound("Group not found: " + id);
        return view(group);
    }

    private static GroupView view(Group group) {
        return new GroupView(group.getId(), group.getName(), group.getAccess(),
                !Boolean.FALSE.equals(group.getCmdEnabled()),
                !Boolean.FALSE.equals(group.getAiChatEnabled()));
    }
}
