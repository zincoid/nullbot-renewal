package com.zincoid.nullbot.console.controller;

import com.zincoid.nullbot.api.model.GroupView;
import com.zincoid.nullbot.api.model.PageView;
import com.zincoid.nullbot.console.dto.GroupUpdate;
import com.zincoid.nullbot.core.module.identity.GroupService;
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
 * 查询群、修改权限及移除登记。
 * <p>Lists groups, updates permissions and removes registrations.</p>
 */
@RestController
@RequestMapping("/console/groups")
@SecurityRequirement(name = "console-token")
@RequiredArgsConstructor
public class GroupController {

    private final GroupService groupService;

    /**
     * 分页查询群。
     * <p>Pages groups.</p>
     *
     * @param keyword the keyword to match against the id or name
     * @param page    the one-based page number
     * @param size    the page size
     * @return the group page
     */
    @GetMapping
    public PageView<GroupView> list(
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "1") long page,
            @RequestParam(defaultValue = "20") long size) {
        return groupService.page(keyword, page, size);
    }

    /**
     * 修改群权限。
     * <p>Updates the group permissions.</p>
     *
     * @param id   the platform group id
     * @param body the new group permissions
     * @return the updated group
     */
    @PutMapping("/{id}")
    public GroupView update(@PathVariable String id, @Valid @RequestBody GroupUpdate body) {
        return groupService.updatePermissions(
                id, body.access(), body.cmdEnabled(), body.aiChatEnabled());
    }

    /**
     * 移除群登记及其权限和封禁，保留设置、规则、历史和用量。
     * <p>Removes the group registration, permissions and bans. Settings, rules, history and usage are retained.</p>
     *
     * @param id the platform group id
     * @return an empty response
     */
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable String id) {
        groupService.delete(id);
        return ResponseEntity.noContent().build();
    }
}
