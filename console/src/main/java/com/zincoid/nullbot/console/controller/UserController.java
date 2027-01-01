package com.zincoid.nullbot.console.controller;

import com.zincoid.nullbot.api.exception.BotException;
import com.zincoid.nullbot.api.model.PageView;
import com.zincoid.nullbot.api.model.UserSettings;
import com.zincoid.nullbot.api.model.UserView;
import com.zincoid.nullbot.console.dto.UserSettingUpdate;
import com.zincoid.nullbot.console.dto.UserSettingView;
import com.zincoid.nullbot.console.dto.UserUpdate;
import com.zincoid.nullbot.core.module.config.UserSettingService;
import com.zincoid.nullbot.core.module.identity.UserService;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 查询用户、修改权限与私聊设置及移除登记。
 * <p>Lists users, updates permissions and private settings and removes registrations.</p>
 */
@RestController
@RequestMapping("/console/users")
@SecurityRequirement(name = "console-token")
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;
    private final UserSettingService userSettingService;

    // ════ Accounts ════════════════

    /**
     * 分页查询用户。
     * <p>Pages users.</p>
     *
     * @param keyword the keyword to match against the id or name
     * @param page    the one-based page number
     * @param size    the page size
     * @return the user page
     */
    @GetMapping
    public PageView<UserView> list(
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "1") long page,
            @RequestParam(defaultValue = "20") long size) {
        return userService.page(keyword, page, size);
    }

    /**
     * 修改用户权限。
     * <p>Updates the user permissions.</p>
     *
     * @param id   the platform user id
     * @param body the new user permissions
     * @return the updated user
     */
    @PutMapping("/{id}")
    public UserView update(@PathVariable String id, @Valid @RequestBody UserUpdate body) {
        return userService.updatePermissions(
                id, body.access(), body.privateCmdEnabled(), body.privateAiChatEnabled());
    }

    /**
     * 移除用户登记及其权限和封禁，保留设置、规则、历史和用量。
     * <p>Removes the user registration, permissions and bans. Settings, rules, history and usage are retained.</p>
     *
     * @param id the platform user id
     * @return an empty response
     */
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable String id) {
        userService.delete(id);
        return ResponseEntity.noContent().build();
    }

    // ════ Settings ════════════════

    /**
     * 读取用户设置，缺失时返回默认值。
     * <p>Returns the stored user settings or the defaults without creating a row.</p>
     *
     * @param id the platform user id
     * @return the user settings
     */
    @GetMapping("/{id}/setting")
    public UserSettingView getSetting(@PathVariable String id) {
        requireUser(id);
        return UserSettingView.of(userSettingService.get(id));
    }

    /**
     * 全量更新私聊 AI 设置，省略提示词或传入 null 时清空提示词。
     * <p>Replaces the private AI settings, clearing the prompt when omitted or null.</p>
     *
     * @param id   the platform user id
     * @param body the new private AI settings
     * @return the updated user settings
     */
    @PutMapping("/{id}/setting")
    public UserSettingView updateSetting(@PathVariable String id, @Valid @RequestBody UserSettingUpdate body) {
        requireUser(id);
        String prompt = body.privateAiPrompt() == null ? "" : body.privateAiPrompt().trim();
        userSettingService.update(UserSettings.builder(id)
                .privateAiPrompt(prompt)
                .privateAiEffort(body.privateAiEffort())
                .privateAiInjectionGuardEnabled(body.privateAiInjectionGuardEnabled())
                .privateAiEpisodicMemoryEnabled(body.privateAiEpisodicMemoryEnabled())
                .privateAiSemanticMemoryEnabled(body.privateAiSemanticMemoryEnabled())
                .build());
        return UserSettingView.of(userSettingService.get(id));
    }

    private void requireUser(String id) {
        if (userService.find(id) == null) throw BotException.notFound("User not found: " + id);
    }
}
