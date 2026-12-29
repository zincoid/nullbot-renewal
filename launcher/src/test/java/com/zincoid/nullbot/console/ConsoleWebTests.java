package com.zincoid.nullbot.console;

import com.zincoid.nullbot.api.service.ConfigOperations;
import com.zincoid.nullbot.console.config.ConsoleProperties;
import com.zincoid.nullbot.console.dto.GroupCmdDisableCreate;
import com.zincoid.nullbot.console.dto.GroupKeywordCreate;
import com.zincoid.nullbot.console.dto.GroupKeywordUpdate;
import com.zincoid.nullbot.console.dto.PrivateCmdDisableCreate;
import com.zincoid.nullbot.core.module.usage.AiUsageService;
import com.zincoid.nullbot.core.module.usage.CmdUsageService;
import com.zincoid.nullbot.core.platform.persistence.enums.AiSource;
import com.zincoid.nullbot.core.platform.persistence.enums.ChatType;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {"nullbot.console.token=${random.uuid}", "nullbot.docs.enabled=true"})
@ActiveProfiles("test")
@AutoConfigureMockMvc
class ConsoleWebTests {

    private final MockMvc mvc;
    private final String token;

    @Autowired
    ConsoleWebTests(MockMvc mvc, ConsoleProperties properties) {
        this.mvc = mvc;
        this.token = properties.getToken();
    }

    @Test
    void publicPagesKeepQueryParametersAndRevalidateAssets() throws Exception {
        mvc.perform(get("/console/ui?lang=en"))
                .andExpect(redirectedUrl("/console/ui/index.html?lang=en"));
        mvc.perform(get("/console/ui/login"))
                .andExpect(redirectedUrl("/console/ui/login.html"));
        mvc.perform(get("/console/ui/index.html"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_HTML))
                .andExpect(header().string("Cache-Control", "no-cache"));
    }

    @Test
    void aboutIsPublicAndManagementRequiresTheConfiguredToken() throws Exception {
        mvc.perform(get("/console/about")).andExpect(status().isOk());
        mvc.perform(get("/console/auth")).andExpect(status().isUnauthorized());
        mvc.perform(get("/console/plugins").header("token", "invalid"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.detail").value("Invalid console token"));
        mvc.perform(get("/console/auth").header("token", token)).andExpect(status().isNoContent());
    }

    @Test
    void validationAndServiceErrorsReturnProblemDetails() throws Exception {
        mvc.perform(put("/console/groups/test").header("token", token)
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.detail").value("Access is required"));
        mvc.perform(get("/console/files/-1/content").header("token", token))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.detail").value("File not found: -1"));
    }

    @Test
    void configAcceptsMixedCaseKeysAndPreservesProblemDetails() throws Exception {
        mvc.perform(get("/console/config/CmD_Prefix").header("token", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.key").value("cmd_prefix"))
                .andExpect(jsonPath("$.defaultValue").value("#"));
        mvc.perform(get("/console/config/unknown").header("token", token))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Unknown config key: unknown"));
        mvc.perform(put("/console/config/AI_CHAT_MAX_TOOL_CALLS").header("token", token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"value\":\"-1\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("ai_chat_max_tool_calls must be at least 0"));
    }

    @Test
    @Transactional
    void configDescriptionsMatchPluginsEvenAfterDeletingTheRow(@Autowired ConfigOperations config) throws Exception {
        String description = config.get("cmd_prefix").description();
        String path = "/console/config/cmd_prefix";
        mvc.perform(put(path).header("token", token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"value\":\"!\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.description").value(description))
                .andExpect(jsonPath("$.value").value("!"))
                .andExpect(jsonPath("$.customized").value(true));
        mvc.perform(post(path + "/reset").header("token", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.description").value(description))
                .andExpect(jsonPath("$.value").value("#"))
                .andExpect(jsonPath("$.customized").value(false));

        config.delete("cmd_prefix");
        mvc.perform(get(path).header("token", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.description").value(description))
                .andExpect(jsonPath("$.value").value("#"))
                .andExpect(jsonPath("$.updatedAt").doesNotExist());
        mvc.perform(get("/console/config").header("token", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.key == 'cmd_prefix')].description").value(contains(description)));
        assertThat(config.get("cmd_prefix")).isNull();
    }

    @Test
    void keywordAndDisableRequestsUseTheSameCommandLimit(@Autowired Validator validator) {
        String name = "𠮷".repeat(64);
        for (var request : List.of(GroupKeywordCreate.class, GroupKeywordUpdate.class,
                GroupCmdDisableCreate.class, PrivateCmdDisableCreate.class)) {
            assertThat(validator.validateValue(request, "cmd", name)).isEmpty();
            assertThat(validator.validateValue(request, "cmd", name + "x"))
                    .singleElement().satisfies(error ->
                            assertThat(error.getMessage()).isEqualTo("Command must not exceed 128 characters"));
        }
    }

    @Test
    @Transactional
    void commandUsageSeparatesUsersAndAggregatesTheSameCommand(@Autowired CmdUsageService usage)
            throws Exception {
        String name = "c".repeat(128);
        usage.increase(ChatType.GROUP, "g", "u", name);
        usage.increase(ChatType.GROUP, "g", "v", name);
        usage.increase(ChatType.PRIVATE, "u", "u", name);

        mvc.perform(get("/console/usage").param("days", "1").header("token", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(3))
                .andExpect(jsonPath("$.activeUsers").value(2))
                .andExpect(jsonPath("$.activeGroups").value(1))
                .andExpect(jsonPath("$.cmds[0].key").value(name))
                .andExpect(jsonPath("$.cmds[0].count").value(3))
                .andExpect(jsonPath("$.topUsers[0].count").value(2));
    }

    @Test
    @Transactional
    void aiUsageCreditsAutoChatToAUserNamedSystem(@Autowired AiUsageService usage) throws Exception {
        usage.increase(ChatType.GROUP, "g", "System", AiSource.GROUP_AUTO_CHAT, 12, 5);
        usage.increase(ChatType.GROUP, "g", AiSource.COMPACT, 20, 3);

        mvc.perform(get("/console/ai-usage").param("days", "1").header("token", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.activeUsers").value(1))
                .andExpect(jsonPath("$.topUsers.length()").value(1))
                .andExpect(jsonPath("$.topUsers[0].key").value("System"))
                .andExpect(jsonPath("$.topUsers[0].count").value(1))
                .andExpect(jsonPath("$.topUsers[0].inputTokens").value(12))
                .andExpect(jsonPath("$.topUsers[0].outputTokens").value(5));
    }

    @Test
    void openApiDescribesTheTokenHeaderAndProtectedEndpoints() throws Exception {
        mvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.components.securitySchemes['console-token'].in").value("header"))
                .andExpect(jsonPath("$.components.securitySchemes['console-token'].name").value("token"))
                .andExpect(jsonPath("$.paths['/console/plugins'].get.security[0]['console-token']").isArray());
    }
}
