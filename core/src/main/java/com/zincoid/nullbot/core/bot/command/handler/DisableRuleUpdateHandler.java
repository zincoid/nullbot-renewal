package com.zincoid.nullbot.core.bot.command.handler;

import com.zincoid.nullbot.api.cmd.CmdArgs;
import com.zincoid.nullbot.api.cmd.CmdContext;
import com.zincoid.nullbot.api.model.Access;
import com.zincoid.nullbot.core.module.i18n.DurationText;
import com.zincoid.nullbot.core.module.i18n.Text;
import com.zincoid.nullbot.core.module.identity.UserService;
import com.zincoid.nullbot.core.module.rule.CmdDisableService;
import com.zincoid.nullbot.core.module.rule.DurationParser;
import com.zincoid.nullbot.spi.event.GroupEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 按指令主名处理禁用和解除请求。
 * <p>Applies and removes restrictions using the canonical command name.</p>
 */
@Slf4j
@Order(3)
@Component
@RequiredArgsConstructor
public class DisableRuleUpdateHandler implements CmdHandler {

    private final CmdDisableService cmdDisableService;
    private final UserService userService;

    @Override
    public void handle(CmdContext ctx, CmdChain chain) {
        CmdArgs args = chain.args();
        boolean ban = args.hasOpt("ban", "B");
        boolean unban = args.hasOpt("unban", "U");
        if (!ban && !unban) {
            chain.next();
            return;
        }
        if (ban && unban) throw ctx.warn(Text.DISABLE_CONFLICT);
        if (!args.isEmpty()) throw ctx.warn(Text.DISABLE_UNEXPECTED_ARG, args.peek());
        Target target = target(ctx, args);
        if (!checkPermission(ctx, target)) return;
        String cmd = ctx.cmd().name();
        if (unban) {
            removeRule(ctx, args, target, cmd);
        } else {
            addRule(ctx, args, target, cmd);
        }
    }

    // ════ Rules ═══════════════════

    private void addRule(CmdContext ctx, CmdArgs args, Target target, String cmd) {
        Duration duration = parseDuration(ctx, args);
        LocalDateTime storedExpiry;
        if (target.groupRule()) {
            storedExpiry = cmdDisableService.addGroup(
                    target.groupId(), target.userId(), cmd, duration).getExpiresAt();
        } else {
            storedExpiry = cmdDisableService.addPrivate(
                    target.userId(), cmd, duration).getExpiresAt();
        }
        String state = DurationText.disableState(ctx.language(), storedExpiry);
        ctx.send(Text.DISABLE_ADDED, cmd, targetLabel(ctx, target), state);
    }

    private void removeRule(CmdContext ctx, CmdArgs args, Target target, String cmd) {
        if (args.hasOpt("temp", null)) throw ctx.warn(Text.DISABLE_TEMP_WITH_UNBAN);
        boolean removed = target.groupRule()
                ? cmdDisableService.removeGroup(target.groupId(), target.userId(), cmd)
                : cmdDisableService.removePrivate(target.userId(), cmd);
        if (!removed) throw ctx.warn(Text.DISABLE_NOT_FOUND);
        ctx.send(Text.DISABLE_REMOVED, cmd, targetLabel(ctx, target));
    }

    private Target target(CmdContext ctx, CmdArgs args) {
        String user = userOption(ctx, args);
        if (ctx.event() instanceof GroupEvent e) {
            List<String> mentions = mentions(ctx);
            if (mentions.size() > 1 || (user != null && !mentions.isEmpty())) {
                throw ctx.warn(Text.DISABLE_MULTIPLE_TARGETS);
            }
            String userId = user;
            if (userId == null) {
                userId = mentions.isEmpty() ? CmdDisableService.WHOLE_GROUP : mentions.getFirst();
            }
            return new Target(true, e.groupId(), userId);
        }
        if (user == null) throw ctx.warn(Text.DISABLE_MISSING_USER);
        if (CmdDisableService.WHOLE_GROUP.equals(user)) throw ctx.warn(Text.DISABLE_PRIVATE_WILDCARD);
        return new Target(false, "", user);
    }

    private boolean checkPermission(CmdContext ctx, Target target) {
        Access required = target.groupRule() ? Access.MANAGER : Access.ADMIN;
        Access actual = userService.getAccess(ctx.event().userId());
        if (actual.getValue() < required.getValue()) {
            log.info("Command disable user denied: user={}, required={}, actual={}",
                    ctx.event().userId(), required.getLabel(), actual.getLabel());
            ctx.send(Text.ACCESS_DENIED, required.getValue(), actual.getValue());
            return false;
        }
        return true;
    }

    // ════ Arguments ═══════════════

    private static String userOption(CmdContext ctx, CmdArgs args) {
        String value = args.getOpt("user", null, null);
        if (value == null) return null;
        if ("true".equals(value) || value.isBlank()) {
            throw ctx.warn(Text.DISABLE_EMPTY_USER);
        }
        return value.trim();
    }

    private static List<String> mentions(CmdContext ctx) {
        return ctx.event().content().atIds().stream()
                .filter(id -> id != null && !id.isBlank() && !id.equals(ctx.event().selfId()))
                .toList();
    }

    private static Duration parseDuration(CmdContext ctx, CmdArgs args) {
        String raw = args.getOpt("temp", null, null);
        if (raw == null) return null;
        Duration duration = DurationParser.parse(raw);
        if (duration == null) throw ctx.warn(Text.DISABLE_MALFORMED_TEMP, raw);
        return duration;
    }

    private static String targetLabel(CmdContext ctx, Target target) {
        return CmdDisableService.WHOLE_GROUP.equals(target.userId())
                ? ctx.text(Text.DISABLE_TARGET_GROUP)
                : ctx.text(Text.DISABLE_TARGET_USER, target.userId());
    }

    /**
     * 管理目标：群聊或私聊、群/用户 ID。
     * <p>Management target: group or private chat, and group/user ids.</p>
     *
     * @param groupRule whether the target is a group rule
     * @param groupId   the group id, empty for private rules
     * @param userId    the target user id, or {@code *} for the whole group
     */
    private record Target(boolean groupRule, String groupId, String userId) {
    }
}
