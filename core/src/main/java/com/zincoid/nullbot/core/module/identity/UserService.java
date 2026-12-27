package com.zincoid.nullbot.core.module.identity;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.zincoid.nullbot.api.exception.BotException;
import com.zincoid.nullbot.api.model.Access;
import com.zincoid.nullbot.api.model.PageView;
import com.zincoid.nullbot.api.model.UserView;
import com.zincoid.nullbot.api.service.UserOperations;
import com.zincoid.nullbot.core.platform.persistence.PageUtils;
import com.zincoid.nullbot.core.platform.persistence.mapper.UserMapper;
import com.zincoid.nullbot.core.platform.persistence.po.User;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.Collection;
import java.util.List;

/**
 * 管理用户身份、权限和私聊开关。
 * <p>Manages user identities, permissions and private chat preferences.</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class UserService implements UserOperations {

    private final UserMapper userMapper;

    // ════ Query ═══════════════════

    @Override
    public UserView find(String id) {
        User user = userMapper.selectById(id);
        return user == null ? null : view(user);
    }

    @Override
    public List<UserView> findAll(Collection<String> ids) {
        if (ids.isEmpty()) return List.of();
        return userMapper.selectByIds(ids).stream().map(UserService::view).toList();
    }

    @Override
    public PageView<UserView> page(String keyword, long page, long size) {
        String key = keyword == null || keyword.isBlank() ? null : keyword.trim();
        var query = Wrappers.lambdaQuery(User.class)
                .and(key != null, q -> q.like(User::getId, key).or().like(User::getName, key))
                .orderByAsc(User::getId);
        var result = userMapper.selectPage(PageUtils.of(page, size), query);
        return PageUtils.view(result, UserService::view);
    }

    // ════ Records ═════════════════

    @Override
    public void register(String id, String name) {
        if (id == null || id.isBlank()) throw BotException.invalid("Missing key: id");
        if (name == null || name.isBlank()) throw BotException.invalid("Missing key: name");
        User user = userMapper.selectById(id);
        if (user == null) {
            userMapper.insert(new User(id, name));
            log.info("User registered: {}", id);
        } else if (!name.equals(user.getName())) {
            userMapper.update(Wrappers.lambdaUpdate(User.class)
                    .eq(User::getId, id)
                    .set(User::getName, name));
        }
    }

    @Override
    public void update(String id, String name) {
        if (name == null) throw BotException.invalid("Missing name: " + id);
        int updated = userMapper.update(Wrappers.lambdaUpdate(User.class)
                .eq(User::getId, id)
                .set(User::getName, name));
        if (updated == 0) throw BotException.notFound("User not found: " + id);
    }

    @Override
    public void delete(String id) {
        if (userMapper.deleteById(id) == 0) throw BotException.notFound("User not found: " + id);
        log.info("User deleted: {}", id);
    }

    // ════ Permissions ═════════════

    @Override
    public Access getAccess(String id) {
        User user = userMapper.selectById(id);
        if (user == null) throw BotException.notFound("User not found: " + id);
        return user.getAccess();
    }

    @Override
    public boolean isBanned(String id) {
        if (id == null || id.isBlank()) return false;
        User user = userMapper.selectById(id);
        return user != null && user.getAccess() == Access.BANNED;
    }

    @Override
    public boolean isPrivateCmdEnabled(String id) {
        if (id == null || id.isBlank()) return false;
        User user = userMapper.selectById(id);
        return user != null && Boolean.TRUE.equals(user.getPrivateCmdEnabled());
    }

    @Override
    public boolean isPrivateAiChatEnabled(String id) {
        if (id == null || id.isBlank()) return false;
        User user = userMapper.selectById(id);
        return user != null && Boolean.TRUE.equals(user.getPrivateAiChatEnabled());
    }

    @Override
    public UserView updatePermissions(
            String id, Access access, Boolean privateCmdEnabled, Boolean privateAiChatEnabled) {
        if (access == null) throw BotException.invalid("Missing key: access");
        userMapper.update(Wrappers.lambdaUpdate(User.class)
                .eq(User::getId, id)
                .set(User::getAccess, access)
                .set(privateCmdEnabled != null, User::getPrivateCmdEnabled, privateCmdEnabled)
                .set(privateAiChatEnabled != null, User::getPrivateAiChatEnabled, privateAiChatEnabled));
        User user = userMapper.selectById(id);
        if (user == null) throw BotException.notFound("User not found: " + id);
        return view(user);
    }

    private static UserView view(User user) {
        return new UserView(user.getId(), user.getName(), user.getAccess(),
                Boolean.TRUE.equals(user.getPrivateCmdEnabled()),
                Boolean.TRUE.equals(user.getPrivateAiChatEnabled()));
    }
}
