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
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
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
        return list(ChatType.GROUP, requireId(groupId, "groupId"));
    }

    public CmdDisable findGroup(String groupId, String userId, String cmd) {
        return find(ChatType.GROUP, requireId(groupId, "groupId"),
                requireId(userId, "userId"), Cmd.requireName(cmd).trim());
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
    @Transactional
    public CmdDisable addGroup(String groupId, String userId, String cmd, Duration duration) {
        return add(ChatType.GROUP, requireId(groupId, "groupId"),
                requireId(userId, "userId"), Cmd.requireName(cmd).trim(), duration);
    }

    public boolean removeGroup(String groupId, String userId, String cmd) {
        return remove(ChatType.GROUP, requireId(groupId, "groupId"),
                requireId(userId, "userId"), Cmd.requireName(cmd).trim());
    }

    // ════ Private ═════════════════

    public List<CmdDisable> listPrivate(String userId) {
        return list(ChatType.PRIVATE, privateUserId(userId));
    }

    public CmdDisable findPrivate(String userId, String cmd) {
        String id = privateUserId(userId);
        return find(ChatType.PRIVATE, id, id, Cmd.requireName(cmd).trim());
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
    @Transactional
    public CmdDisable addPrivate(String userId, String cmd, Duration duration) {
        String id = privateUserId(userId);
        return add(ChatType.PRIVATE, id, id, Cmd.requireName(cmd).trim(), duration);
    }

    public boolean removePrivate(String userId, String cmd) {
        String id = privateUserId(userId);
        return remove(ChatType.PRIVATE, id, id, Cmd.requireName(cmd).trim());
    }

    // ════ Helpers ═════════════════

    private List<CmdDisable> list(ChatType chatType, String targetId) {
        var rules = cmdDisableMapper.selectList(inChat(chatType, targetId));
        LocalDateTime now = LocalDateTime.now();
        return rules.stream()
                .filter(rule -> active(rule, now))
                .sorted(Comparator
                        .comparing(CmdDisable::getCmd, String.CASE_INSENSITIVE_ORDER)
                        .thenComparing(rule -> chatType == ChatType.GROUP
                                && !WHOLE_GROUP.equals(rule.getUserId()))
                        .thenComparing(CmdDisable::getUserId))
                .toList();
    }

    private CmdDisable find(ChatType chatType, String targetId, String userId, String cmd) {
        CmdDisable rule = cmdDisableMapper.selectOne(ruleKey(chatType, targetId, userId, cmd));
        return rule != null && active(rule, LocalDateTime.now()) ? rule : null;
    }

    private CmdDisable add(
            ChatType chatType, String targetId, String userId, String cmd, Duration duration) {
        LocalDateTime expiresAt = duration == null ? null
                : LocalDateTime.now().plus(duration).truncatedTo(ChronoUnit.MILLIS);
        CmdDisable rule = CmdDisable.builder()
                .chatType(chatType)
                .targetId(targetId)
                .userId(userId)
                .cmd(cmd)
                .expiresAt(expiresAt)
                .build();
        cmdDisableMapper.upsert(rule);
        CmdDisable stored = cmdDisableMapper.selectStored(rule);
        log.info("Command disable saved: type={}, target={}, user={}, cmd={}, expires={}",
                chatType.getLabel(), targetId, userId, cmd, stored.getExpiresAt());
        return stored;
    }

    private boolean remove(ChatType chatType, String targetId, String userId, String cmd) {
        boolean removed = cmdDisableMapper.delete(ruleKey(chatType, targetId, userId, cmd)) > 0;
        if (removed) {
            log.info("Command disable removed: type={}, target={}, user={}, cmd={}",
                    chatType.getLabel(), targetId, userId, cmd);
        }
        return removed;
    }

    private static LambdaQueryWrapper<CmdDisable> inChat(ChatType chatType, String targetId) {
        return Wrappers.lambdaQuery(CmdDisable.class)
                .eq(CmdDisable::getChatType, chatType)
                .eq(CmdDisable::getTargetId, targetId);
    }

    private static LambdaQueryWrapper<CmdDisable> ruleKey(
            ChatType chatType, String targetId, String userId, String cmd) {
        return inChat(chatType, targetId)
                .eq(CmdDisable::getCmd, cmd)
                .eq(CmdDisable::getUserId, userId);
    }

    private static boolean active(CmdDisable rule, LocalDateTime now) {
        return rule.getExpiresAt() == null || rule.getExpiresAt().isAfter(now);
    }

    private static String privateUserId(String userId) {
        String id = requireId(userId, "userId");
        if (WHOLE_GROUP.equals(id)) throw BotException.invalid("Private userId cannot be *");
        return id;
    }

    private static String requireId(String value, String field) {
        if (value == null || value.isBlank()) throw BotException.invalid("Missing key: " + field);
        String id = value.trim();
        if (id.length() > 64) throw BotException.invalid(field + " must not exceed 64 characters");
        return id;
    }
}
