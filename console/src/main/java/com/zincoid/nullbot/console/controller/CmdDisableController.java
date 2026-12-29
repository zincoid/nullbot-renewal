package com.zincoid.nullbot.console.controller;

import com.zincoid.nullbot.api.cmd.Cmd;
import com.zincoid.nullbot.api.exception.BotException;
import com.zincoid.nullbot.console.dto.CmdDisableView;
import com.zincoid.nullbot.console.dto.GroupCmdDisableCreate;
import com.zincoid.nullbot.console.dto.PrivateCmdDisableCreate;
import com.zincoid.nullbot.console.web.ConsoleValidation;
import com.zincoid.nullbot.core.bot.BotCatalog;
import com.zincoid.nullbot.core.module.rule.CmdDisableService;
import com.zincoid.nullbot.core.module.rule.DurationParser;
import com.zincoid.nullbot.core.platform.persistence.po.CmdDisable;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;
import java.util.List;

/**
 * 控制台指令禁用接口：分别管理群聊与私聊规则。
 * <p>Console command-disable API: manages group-chat and private-chat rules separately.</p>
 */
@RestController
@RequestMapping("/console")
@SecurityRequirement(name = "console-token")
@RequiredArgsConstructor
public class CmdDisableController {

    private final CmdDisableService cmdDisableService;
    private final BotCatalog catalog;

    // ════ Group ═══════════════════

    /**
     * 列出群内生效的禁用规则。
     * <p>Lists the active disable rules of a group.</p>
     *
     * @param groupId platform group id
     * @return the active rules
     */
    @GetMapping("/groups/{groupId}/cmd-disables")
    public List<CmdDisableView> listGroup(@PathVariable String groupId) {
        String validatedGroupId = ConsoleValidation.required(groupId, 64, "groupId");
        return cmdDisableService.listGroup(validatedGroupId).stream().map(CmdDisableView::of).toList();
    }

    /**
     * 添加或更新群内禁用规则。
     * <p>Adds or updates a group disable rule.</p>
     *
     * @param groupId platform group id
     * @param body    the new rule; {@code userId = *} means the whole group
     * @return the stored rule
     */
    @PostMapping("/groups/{groupId}/cmd-disables")
    public CmdDisableView addGroup(
            @PathVariable String groupId,
            @Valid @RequestBody GroupCmdDisableCreate body) {
        String validatedGroupId = ConsoleValidation.required(groupId, 64, "groupId");
        String validatedUserId = ConsoleValidation.required(body.userId(), 64, "userId");
        CmdDisable rule = cmdDisableService.addGroup(
                validatedGroupId, validatedUserId, command(body.cmd()), parseDuration(body.duration()));
        return CmdDisableView.of(rule);
    }

    /**
     * 解除一条群内禁用规则。
     * <p>Removes a group disable rule.</p>
     *
     * @param groupId platform group id
     * @param cmd     the canonical command name
     * @param userId  the target user id, {@code *} for the whole group
     * @return an empty response
     */
    @DeleteMapping("/groups/{groupId}/cmd-disables/{cmd}")
    public ResponseEntity<Void> removeGroup(
            @PathVariable String groupId,
            @PathVariable String cmd,
            @RequestParam(required = false) String userId) {
        String validatedGroupId = ConsoleValidation.required(groupId, 64, "groupId");
        String validatedUserId = ConsoleValidation.required(userId, 64, "userId");
        String name = ConsoleValidation.required(cmd, Cmd.MAX_NAME_LENGTH, "cmd");
        if (!cmdDisableService.removeGroup(validatedGroupId, validatedUserId, name)) {
            throw BotException.notFound("Disable rule not found: " + name);
        }
        return ResponseEntity.noContent().build();
    }

    // ════ Private ═════════════════

    /**
     * 列出用户私聊中生效的禁用规则。
     * <p>Lists the active disable rules of a private chat.</p>
     *
     * @param userId platform user id
     * @return the active rules
     */
    @GetMapping("/users/{userId}/cmd-disables")
    public List<CmdDisableView> listPrivate(@PathVariable String userId) {
        String validatedUserId = ConsoleValidation.required(userId, 64, "userId");
        return cmdDisableService.listPrivate(validatedUserId).stream().map(CmdDisableView::of).toList();
    }

    /**
     * 添加或更新私聊禁用规则。
     * <p>Adds or updates a private disable rule.</p>
     *
     * @param userId platform user id
     * @param body   the new rule
     * @return the stored rule
     */
    @PostMapping("/users/{userId}/cmd-disables")
    public CmdDisableView addPrivate(
            @PathVariable String userId,
            @Valid @RequestBody PrivateCmdDisableCreate body) {
        String validatedUserId = ConsoleValidation.required(userId, 64, "userId");
        CmdDisable rule = cmdDisableService.addPrivate(
                validatedUserId, command(body.cmd()), parseDuration(body.duration()));
        return CmdDisableView.of(rule);
    }

    /**
     * 解除一条私聊禁用规则。
     * <p>Removes a private disable rule.</p>
     *
     * @param userId platform user id
     * @param cmd    the canonical command name
     * @return an empty response
     */
    @DeleteMapping("/users/{userId}/cmd-disables/{cmd}")
    public ResponseEntity<Void> removePrivate(
            @PathVariable String userId,
            @PathVariable String cmd) {
        String validatedUserId = ConsoleValidation.required(userId, 64, "userId");
        String name = ConsoleValidation.required(cmd, Cmd.MAX_NAME_LENGTH, "cmd");
        if (!cmdDisableService.removePrivate(validatedUserId, name)) {
            throw BotException.notFound("Disable rule not found: " + name);
        }
        return ResponseEntity.noContent().build();
    }

    // ════ Helpers ═════════════════

    private String command(String raw) {
        String name = ConsoleValidation.required(raw, Cmd.MAX_NAME_LENGTH, "cmd");
        return catalog.commandName(name)
                .orElseThrow(() -> BotException.invalid("Unknown command: " + name));
    }

    private static Duration parseDuration(String raw) {
        String value = ConsoleValidation.text(raw, 20, "duration");
        if (value == null) return null;
        Duration duration = DurationParser.parse(value);
        if (duration == null) throw BotException.invalid("Malformed duration: " + value);
        return duration;
    }
}
