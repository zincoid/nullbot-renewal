package com.zincoid.nullbot.console;

import com.zincoid.nullbot.console.config.ConsoleProperties;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
    void openApiDescribesTheTokenHeaderAndProtectedEndpoints() throws Exception {
        mvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.components.securitySchemes['console-token'].in").value("header"))
                .andExpect(jsonPath("$.components.securitySchemes['console-token'].name").value("token"))
                .andExpect(jsonPath("$.paths['/console/plugins'].get.security[0]['console-token']").isArray());
    }
}
