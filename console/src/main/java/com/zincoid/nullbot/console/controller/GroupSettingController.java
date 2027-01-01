package com.zincoid.nullbot.console.controller;

import com.zincoid.nullbot.api.model.GroupSettings;
import com.zincoid.nullbot.console.dto.GroupSettingUpdate;
import com.zincoid.nullbot.console.dto.GroupSettingView;
import com.zincoid.nullbot.console.web.ConsoleValidation;
import com.zincoid.nullbot.core.module.config.GroupSettingService;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 控制台群设置接口：读取与更新单个群的设置。
 * <p>Console group setting API: reads and updates the settings of one group.</p>
 */
@RestController
@RequestMapping("/console/groups/{groupId}/setting")
@SecurityRequirement(name = "console-token")
@RequiredArgsConstructor
public class GroupSettingController {

    private final GroupSettingService groupSettingService;

    /**
     * 读取群设置，缺失时返回默认值。
     * <p>Returns the stored group settings or the defaults without creating a row.</p>
     *
     * @param groupId the platform group id
     * @return the group settings
     */
    @GetMapping
    public GroupSettingView get(@PathVariable String groupId) {
        return GroupSettingView.of(groupSettingService.get(
                ConsoleValidation.required(groupId, 64, "groupId")));
    }

    /**
     * 全量更新群设置，省略提示词或传入 null 时清空提示词。
     * <p>Replaces the group settings, clearing the prompt when omitted or null.</p>
     *
     * @param groupId the platform group id
     * @param body    the new settings
     * @return the updated settings
     */
    @PutMapping
    public GroupSettingView update(
            @PathVariable String groupId,
            @Valid @RequestBody GroupSettingUpdate body) {
        String id = ConsoleValidation.required(groupId, 64, "groupId");
        String prompt = body.aiPrompt() == null ? "" : body.aiPrompt().trim();
        GroupSettings setting = GroupSettings.builder(id)
                .language(body.language())
                .joinNoticeEnabled(body.joinNoticeEnabled())
                .leaveNoticeEnabled(body.leaveNoticeEnabled())
                .antiRecallEnabled(body.antiRecallEnabled())
                .limitEnabled(body.limitEnabled())
                .limitScope(body.limitScope())
                .limitCapacity(body.limitCapacity())
                .limitRefill(body.limitRefill())
                .limitInterval(body.limitInterval())
                .aiPrompt(prompt)
                .aiEffort(body.aiEffort())
                .aiAutoChatEnabled(body.aiAutoChatEnabled())
                .aiChatFrequency(body.aiChatFrequency())
                .aiInjectionGuardEnabled(body.aiInjectionGuardEnabled())
                .aiEpisodicMemoryEnabled(body.aiEpisodicMemoryEnabled())
                .aiSemanticMemoryEnabled(body.aiSemanticMemoryEnabled())
                .build();
        groupSettingService.update(setting);
        return GroupSettingView.of(groupSettingService.get(id));
    }
}
