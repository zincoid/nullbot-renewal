package com.zincoid.nullbot.core.module.rule;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.zincoid.nullbot.api.cmd.Cmd;
import com.zincoid.nullbot.api.exception.BotException;
import com.zincoid.nullbot.core.platform.persistence.enums.ChatType;
import com.zincoid.nullbot.core.platform.persistence.mapper.CmdDisableMapper;
import com.zincoid.nullbot.core.platform.persistence.po.CmdDisable;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;

/**
 * 管理群聊和私聊的指令禁用规则。
 * <p>Manages command restrictions in group and private chats.</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CmdDisableService {

    /**
     * 整群规则的用户标识。
     * <p>User ID reserved for group-wide rules.</p>
     */
    public static final String WHOLE_GROUP = "*";

    private final CmdDisableMapper cmdDisableMapper;

    // ════ Group ═══════════════════

    /**
     * 列出群聊中生效的规则，按指令名、整群优先、用户 ID 排序。
     * <p>Lists the active rules of a group, ordered by command name, whole-group first, then user id.</p>
     *
     * @param groupId group id
     * @return the active rules
     */
    public List<CmdDisable> listGroup(String groupId) {
        return list(ChatType.GROUP, require(groupId, "groupId"));
    }

    public CmdDisable findGroup(String groupId, String userId, String cmd) {
        return find(ChatType.GROUP, require(groupId, "groupId"),
                require(userId, "userId"), Cmd.requireName(cmd).trim());
    }

    /**
     * 添加或更新群聊规则，永久规则优先。
     * <p>Adds or updates a group rule without shortening a permanent restriction.</p>
     *
     * @param groupId  group id
     * @param userId   user id, {@code *} for a whole group
     * @param cmd      the canonical command name
     * @param duration the disable duration, or null for a permanent rule
     * @return the stored rule
     */
    public CmdDisable addGroup(String groupId, String userId, String cmd, Duration duration) {
        return add(ChatType.GROUP, require(groupId, "groupId"),
                require(userId, "userId"), Cmd.requireName(cmd).trim(), duration);
    }

    public boolean removeGroup(String groupId, String userId, String cmd) {
        return remove(ChatType.GROUP, require(groupId, "groupId"),
                require(userId, "userId"), Cmd.requireName(cmd).trim());
    }

    // ════ Private ═════════════════

    public List<CmdDisable> listPrivate(String userId) {
        return list(ChatType.PRIVATE, require(userId, "userId"));
    }

    public CmdDisable findPrivate(String userId, String cmd) {
        String privateChatId = require(userId, "userId");
        return find(ChatType.PRIVATE, privateChatId, privateChatId, Cmd.requireName(cmd).trim());
    }

    /**
     * 添加或更新私聊规则，永久规则优先。
     * <p>Adds or updates a private rule without shortening a permanent restriction.</p>
     *
     * @param userId   user id
     * @param cmd      the canonical command name
     * @param duration the disable duration, or null for a permanent rule
     * @return the stored rule
     */
    public CmdDisable addPrivate(String userId, String cmd, Duration duration) {
        String privateChatId = require(userId, "userId");
        return add(ChatType.PRIVATE, privateChatId, privateChatId, Cmd.requireName(cmd).trim(), duration);
    }

    public boolean removePrivate(String userId, String cmd) {
        String privateChatId = require(userId, "userId");
        return remove(ChatType.PRIVATE, privateChatId, privateChatId, Cmd.requireName(cmd).trim());
    }

    // ════ Helpers ═════════════════

    private List<CmdDisable> list(ChatType chatType, String chatId) {
        return cmdDisableMapper.selectList(Wrappers.lambdaQuery(CmdDisable.class)
                .eq(CmdDisable::getChatType, chatType)
                .eq(CmdDisable::getChatId, chatId))
                .stream()
                .filter(rule -> !expired(rule.getExpiresAt()))
                .sorted(Comparator
                        .comparing(CmdDisable::getCmd, String.CASE_INSENSITIVE_ORDER)
                        .thenComparing(rule -> chatType == ChatType.GROUP
                                && !WHOLE_GROUP.equals(rule.getUserId()))
                        .thenComparing(CmdDisable::getUserId))
                .toList();
    }

    private CmdDisable find(ChatType chatType, String chatId, String userId, String cmd) {
        CmdDisable rule = cmdDisableMapper.selectOne(ruleKey(chatType, chatId, userId, cmd));
        return rule == null || expired(rule.getExpiresAt()) ? null : rule;
    }

    private CmdDisable add(
            ChatType chatType, String chatId, String userId, String cmd, Duration duration) {
        CmdDisable existing = cmdDisableMapper.selectOne(ruleKey(chatType, chatId, userId, cmd));
        if (existing != null && existing.getExpiresAt() == null) return existing;
        LocalDateTime expiresAt = duration == null ? null : LocalDateTime.now().plus(duration);
        if (existing != null) {
            int updated = cmdDisableMapper.update(Wrappers.lambdaUpdate(CmdDisable.class)
                    .eq(CmdDisable::getId, existing.getId())
                    .set(CmdDisable::getExpiresAt, expiresAt));
            if (updated == 0) throw BotException.notFound("Command disable not found: " + cmd);
            existing.setExpiresAt(expiresAt);
            log.info("Command disable updated: type={}, chat={}, user={}, cmd={}, expires={}",
                    chatType.getLabel(), chatId, userId, cmd, expiresAt);
            return existing;
        }
        CmdDisable rule = CmdDisable.builder()
                .chatType(chatType)
                .chatId(chatId)
                .userId(userId)
                .cmd(cmd)
                .expiresAt(expiresAt)
                .build();
        if (cmdDisableMapper.insert(rule) == 0) {
            throw BotException.internal("Command disable insert failed: " + cmd);
        }
        log.info("Command disable added: type={}, chat={}, user={}, cmd={}, expires={}",
                chatType.getLabel(), chatId, userId, cmd, expiresAt);
        return rule;
    }

    private boolean remove(ChatType chatType, String chatId, String userId, String cmd) {
        boolean removed = cmdDisableMapper.delete(ruleKey(chatType, chatId, userId, cmd)) > 0;
        if (removed) {
            log.info("Command disable removed: type={}, chat={}, user={}, cmd={}",
                    chatType.getLabel(), chatId, userId, cmd);
        }
        return removed;
    }

    private static LambdaQueryWrapper<CmdDisable> ruleKey(
            ChatType chatType, String chatId, String userId, String cmd) {
        return Wrappers.lambdaQuery(CmdDisable.class)
                .eq(CmdDisable::getChatType, chatType)
                .eq(CmdDisable::getChatId, chatId)
                .eq(CmdDisable::getUserId, userId)
                .eq(CmdDisable::getCmd, cmd);
    }

    private static boolean expired(LocalDateTime expiresAt) {
        return expiresAt != null && !expiresAt.isAfter(LocalDateTime.now());
    }

    private static String require(String value, String field) {
        if (value == null || value.isBlank()) throw BotException.invalid("Missing key: " + field);
        return value.trim();
    }
}
