package com.zincoid.nullbot.console.controller;

import com.zincoid.nullbot.console.dto.GroupKeywordCreate;
import com.zincoid.nullbot.console.dto.GroupKeywordUpdate;
import com.zincoid.nullbot.console.dto.GroupKeywordView;
import com.zincoid.nullbot.core.module.rule.GroupKeywordService;
import com.zincoid.nullbot.core.platform.persistence.po.GroupKeyword;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 管理指定群的关键词规则。
 * <p>Manages keyword rules for a single group.</p>
 */
@RestController
@RequestMapping("/console/groups/{groupId}/keywords")
@SecurityRequirement(name = "console-token")
@RequiredArgsConstructor
public class GroupKeywordController {

    private final GroupKeywordService groupKeywordService;

    /**
     * 列出群内全部关键词规则。
     * <p>Lists all keyword rules of the group.</p>
     *
     * @param groupId the platform group id
     * @return the keyword rules
     */
    @GetMapping
    public List<GroupKeywordView> list(@PathVariable String groupId) {
        return groupKeywordService.listAll(groupId.trim()).stream().map(GroupKeywordView::of).toList();
    }

    /**
     * 新增关键词规则。
     * <p>Creates a keyword rule.</p>
     *
     * @param groupId the platform group id
     * @param body    the new rule
     * @return the created rule
     */
    @PostMapping
    public ResponseEntity<GroupKeywordView> add(
            @PathVariable String groupId,
            @Valid @RequestBody GroupKeywordCreate body) {
        GroupKeyword rule = groupKeywordService.add(
                groupId.trim(), body.keyword().trim(), body.cmd().trim(), body.args());
        return ResponseEntity.status(HttpStatus.CREATED).body(GroupKeywordView.of(rule));
    }

    /**
     * 修改关键词规则。
     * <p>Updates a keyword rule.</p>
     *
     * @param groupId the platform group id
     * @param id      the rule id
     * @param body    the new rule
     * @return the updated rule
     */
    @PutMapping("/{id}")
    public GroupKeywordView update(
            @PathVariable String groupId,
            @PathVariable Long id,
            @Valid @RequestBody GroupKeywordUpdate body) {
        GroupKeyword rule = groupKeywordService.update(
                groupId.trim(), id, body.keyword().trim(), body.cmd().trim(), body.args());
        return GroupKeywordView.of(rule);
    }

    /**
     * 启用关键词规则。
     * <p>Enables a keyword rule.</p>
     *
     * @param groupId the platform group id
     * @param id      the rule id
     * @return an empty response
     */
    @PostMapping("/{id}/enable")
    public ResponseEntity<Void> enable(@PathVariable String groupId, @PathVariable Long id) {
        groupKeywordService.setEnabled(groupId.trim(), id, true);
        return ResponseEntity.noContent().build();
    }

    /**
     * 禁用关键词规则。
     * <p>Disables a keyword rule.</p>
     *
     * @param groupId the platform group id
     * @param id      the rule id
     * @return an empty response
     */
    @PostMapping("/{id}/disable")
    public ResponseEntity<Void> disable(@PathVariable String groupId, @PathVariable Long id) {
        groupKeywordService.setEnabled(groupId.trim(), id, false);
        return ResponseEntity.noContent().build();
    }

    /**
     * 删除关键词规则。
     * <p>Deletes a keyword rule.</p>
     *
     * @param groupId the platform group id
     * @param id      the rule id
     * @return an empty response
     */
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable String groupId, @PathVariable Long id) {
        groupKeywordService.delete(groupId.trim(), id);
        return ResponseEntity.noContent().build();
    }
}
