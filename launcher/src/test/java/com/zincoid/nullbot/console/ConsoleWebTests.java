package com.zincoid.nullbot.console;

import com.zincoid.nullbot.api.cmd.Cmd;
import com.zincoid.nullbot.api.cmd.CmdMapping;
import com.zincoid.nullbot.api.model.Access;
import com.zincoid.nullbot.api.model.BizType;
import com.zincoid.nullbot.api.model.GroupSettings;
import com.zincoid.nullbot.api.service.ConfigOperations;
import com.zincoid.nullbot.api.service.FileOperations;
import com.zincoid.nullbot.api.service.GroupOperations;
import com.zincoid.nullbot.api.service.QuoteOperations;
import com.zincoid.nullbot.api.service.UserOperations;
import com.zincoid.nullbot.console.config.ConsoleProperties;
import com.zincoid.nullbot.console.dto.GroupCmdDisableCreate;
import com.zincoid.nullbot.console.dto.GroupKeywordCreate;
import com.zincoid.nullbot.console.dto.GroupKeywordUpdate;
import com.zincoid.nullbot.console.dto.PrivateCmdDisableCreate;
import com.zincoid.nullbot.core.bot.command.CmdDispatcher;
import com.zincoid.nullbot.core.bot.command.CmdRegistry;
import com.zincoid.nullbot.core.module.ai.memory.MemoryService;
import com.zincoid.nullbot.core.module.content.MessageService;
import com.zincoid.nullbot.core.module.usage.AiUsageService;
import com.zincoid.nullbot.core.module.usage.CmdUsageService;
import com.zincoid.nullbot.core.platform.persistence.enums.AiSource;
import com.zincoid.nullbot.core.platform.persistence.enums.ChatType;
import com.zincoid.nullbot.core.platform.persistence.enums.MessageRole;
import com.zincoid.nullbot.core.platform.persistence.mapper.AttachmentMapper;
import com.zincoid.nullbot.core.platform.persistence.po.Attachment;
import com.zincoid.nullbot.core.platform.persistence.po.Message;
import com.zincoid.nullbot.core.platform.storage.FileStorage;
import com.zincoid.nullbot.spi.event.GroupMsgEvent;
import com.zincoid.nullbot.spi.model.GroupInfo;
import com.zincoid.nullbot.spi.model.MsgContent;
import com.zincoid.nullbot.spi.model.MsgSegment;
import com.zincoid.nullbot.spi.port.BotClient;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

import java.io.ByteArrayInputStream;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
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
    @Transactional
    void consoleUploadsStayDistinctFromAUserNamedConsole(
            @Autowired FileOperations files, @Autowired JsonMapper json) throws Exception {
        String path = "/console/files";
        byte[] bytes = {'a', 'b'};
        var upload = new MockMultipartFile("file", "same.bin", "application/octet-stream", bytes);
        var platform = files.save("console", BizType.IMAGE, upload.getOriginalFilename(),
                new ByteArrayInputStream(bytes), null);
        String limit = "图".repeat(256);
        var result = mvc.perform(multipart(path).file(upload).header("token", token)
                        .param("type", "0").param("description", limit))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.userId").value(nullValue()))
                .andExpect(jsonPath("$.description").value(limit))
                .andExpect(jsonPath("$.stored").doesNotHaveJsonPath())
                .andReturn().getResponse();
        long id = json.readTree(result.getContentAsByteArray()).get("id").asLong();
        var saved = files.find(id);
        assertThat(saved.userId()).isNull();
        assertThat(saved.stored()).isNotEqualTo(platform.stored());
        mvc.perform(get(path).header("token", token))
                .andExpect(jsonPath("$.items[0].userId").value(nullValue()))
                .andExpect(jsonPath("$.items[1].userId").value("console"));
        mvc.perform(put(path + "/" + id).header("token", token).contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsBytes(Map.of("original", limit, "description", limit))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.original").value(limit));
        assertThat(files.find(id).stored()).isEqualTo(saved.stored());
        mvc.perform(get(path + "/" + id + "/content").header("token", token))
                .andExpect(status().isOk()).andExpect(content().bytes(bytes));
        mvc.perform(multipart(path).file(upload).header("token", token)
                        .param("type", "0").param("description", limit + "x"))
                .andExpect(status().isBadRequest());
        for (String field : List.of("original", "description")) {
            var body = json.createObjectNode().put("original", "name").put(field, limit + "x");
            mvc.perform(put(path + "/" + id).header("token", token).contentType(MediaType.APPLICATION_JSON)
                            .content(json.writeValueAsBytes(body)))
                    .andExpect(status().isBadRequest());
        }
    }

    @Test
    @Transactional
    void quoteViewsRetainTheOriginalAttribution(
            @Autowired QuoteOperations quotes, @Autowired UserOperations users) throws Exception {
        users.register("007", "Alice");
        String text = "  line one\n" + "好".repeat(1001);
        var saved = quotes.add("007", "Alice", text);
        users.update("007", "Bob");
        users.delete("007");

        mvc.perform(get("/console/quotes").header("token", token).param("keyword", "lic"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].userId").value("007"))
                .andExpect(jsonPath("$.items[0].nickname").value("Alice"))
                .andExpect(jsonPath("$.items[0].text").value(text))
                .andExpect(jsonPath("$.items[0].time").isString());
        mvc.perform(delete("/console/quotes/{id}", saved.id()).header("token", token))
                .andExpect(status().isNoContent());
        assertThat(quotes.find(saved.id())).isNull();
    }

    @Test
    @Transactional
    void attachmentsRequireTheSelectedChatAndRecord(
            @Autowired MessageService messages, @Autowired AttachmentMapper attachments,
            @Autowired FileStorage storage) throws Exception {
        String target = "x".repeat(64);
        String chat = "g:" + target;
        var message = Message.builder().chatType(ChatType.GROUP).targetId(target)
                .senderId("sender").senderName("Alice").role(MessageRole.USER).content("[Image]");
        var first = message.externalId("9").build();
        var second = message.externalId("10").build();
        messages.record(first);
        messages.record(second);
        byte[] bytes = {(byte) 0x89, 'P', 'N', 'G'};
        var saved = storage.save("test.png", new ByteArrayInputStream(bytes));
        var image = Attachment.builder().messageId(first.getId()).original(saved.original()).stored(saved.stored())
                .size(saved.size()).createdAt(first.getCreatedAt()).build();
        attachments.insert(image);

        mvc.perform(get("/console/messages").header("token", token).param("chatId", chat))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value("9"))
                .andExpect(jsonPath("$[0].recordId").isString())
                .andExpect(jsonPath("$[0].recordId").value(first.getId().toString()))
                .andExpect(jsonPath("$[0].attachmentCount").value(1))
                .andExpect(jsonPath("$[1].attachmentCount").value(0));
        String list = "/console/messages/{id}/attachments";
        String file = list + "/" + image.getId() + "/content";
        mvc.perform(get(list, first.getId()).header("token", token).param("chatId", chat))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].original").value("test.png"));
        mvc.perform(get(file, first.getId()).header("token", token).param("chatId", chat))
                .andExpect(status().isOk()).andExpect(content().bytes(bytes));
        mvc.perform(get(file, second.getId()).header("token", token).param("chatId", chat))
                .andExpect(status().isNotFound());
        for (String path : List.of(list, file)) {
            mvc.perform(get(path, first.getId()).header("token", token).param("chatId", "p:" + target))
                    .andExpect(status().isNotFound());
            mvc.perform(get(path, first.getId()).header("token", token))
                    .andExpect(status().isBadRequest());
            mvc.perform(get(path, first.getId()).header("token", token).param("chatId", "other"))
                    .andExpect(status().isBadRequest());
            mvc.perform(get(path, "bad").header("token", token).param("chatId", chat))
                    .andExpect(status().isBadRequest());
            mvc.perform(get(path, 0).header("token", token).param("chatId", chat))
                    .andExpect(status().isBadRequest());
        }
        mvc.perform(get("/console/messages").header("token", token).param("chatId", chat + "x"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @Transactional
    void memoriesKeepChatAndTypeSeparateEvenWhenIdsMatch(
            @Autowired MemoryService memories, @Autowired JdbcTemplate database) throws Exception {
        String target = "x".repeat(64);
        String chat = "g:" + target;
        var fact = memories.addSemantic(chat, "fact");
        database.update("""
                INSERT INTO episodic_memory (id, chat_type, target_id, content, created_at, updated_at)
                VALUES (?, 0, ?, 'summary', ?, ?)
                """, fact.getId(), target, fact.getCreatedAt(), fact.getUpdatedAt());

        String path = "/console/memories";
        mvc.perform(get(path).header("token", token).param("chatId", chat))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.episodic.type").value("episodic"))
                .andExpect(jsonPath("$.episodic.createdAt").isString())
                .andExpect(jsonPath("$.semantic[0].type").value("semantic"))
                .andExpect(jsonPath("$.semantic[0].updatedAt").isString());
        for (String invalid : List.of("g:", "p: ", "x:1", chat + "x")) {
            mvc.perform(get(path).header("token", token).param("chatId", invalid))
                    .andExpect(status().isBadRequest());
        }
        String one = path + "/semantic/{id}";
        mvc.perform(delete(one, fact.getId()).header("token", token).param("chatId", "p:" + target))
                .andExpect(status().isNotFound());
        mvc.perform(delete(one, fact.getId()).header("token", token).param("chatId", chat))
                .andExpect(status().isNoContent());
        mvc.perform(get(path + "/chats").header("token", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.chatId == '" + chat + "')].episodic").value(contains(1)))
                .andExpect(jsonPath("$[?(@.chatId == '" + chat + "')].semantic").value(contains(0)));
        mvc.perform(delete(path + "/episodic").header("token", token).param("chatId", chat))
                .andExpect(status().isNoContent());
        assertThat(memories.getEpisodic(chat)).isNull();
    }

    @Test
    @Transactional
    void firstHelpRegistersTheGroupUntilCommandsAreEnabled(
            @Autowired CmdDispatcher dispatcher, @Autowired CmdUsageService usage) throws Exception {
        BotClient client = mock(BotClient.class);
        String id = "help-room";
        when(client.getGroupInfo(id)).thenReturn(new GroupInfo(id, "Help room"));
        dispatcher.dispatch(client, new GroupMsgEvent("bot", id, "visitor", "first", "Alice",
                MsgContent.of("#Help"), false));
        verify(client, never()).sendGroupMsg(eq(id), any(MsgContent.class));
        assertThat(usage.total("visitor")).isZero();
        mvc.perform(get("/console/groups").param("keyword", id).header("token", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].id").value(id))
                .andExpect(jsonPath("$.items[0].access").value(0))
                .andExpect(jsonPath("$.items[0].cmdEnabled").value(false))
                .andExpect(jsonPath("$.items[0].aiChatEnabled").value(false));

        mvc.perform(put("/console/groups/{id}", id).header("token", token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"access\":0,\"cmdEnabled\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cmdEnabled").value(true))
                .andExpect(jsonPath("$.aiChatEnabled").value(false));
        dispatcher.dispatch(client, new GroupMsgEvent("bot", id, "visitor", "next", "Alice",
                MsgContent.of("#Help"), false));
        verify(client).sendGroupMsg(eq(id), argThat((MsgContent content) ->
                content.segments().getFirst() instanceof MsgSegment.Image));
        assertThat(usage.total("visitor")).isOne();
    }

    @Test
    @Transactional
    void invalidAccessIsRejectedAndRemovalTargetsOnlyTheSelectedIdentity(
            @Autowired UserOperations users, @Autowired GroupOperations groups) throws Exception {
        users.register("001", "User");
        groups.register("001", "Group");
        for (String endpoint : List.of("/console/users/001", "/console/groups/001")) {
            mvc.perform(put(endpoint).header("token", token)
                            .contentType(MediaType.APPLICATION_JSON).content("{\"access\":99}"))
                    .andExpect(status().isBadRequest());
        }
        assertThat(groups.getAccess("001")).isEqualTo(Access.NORMAL);
        assertThat(users.getAccess("001")).isEqualTo(Access.NORMAL);
        mvc.perform(delete("/console/users/001").header("token", token)).andExpect(status().isNoContent());
        assertThat(users.find("001")).isNull();
        assertThat(groups.find("001")).isNotNull();
        mvc.perform(delete("/console/groups/001").header("token", token)).andExpect(status().isNoContent());
        assertThat(groups.find("001")).isNull();
    }

    @Test
    @Transactional
    void viewingAndSavingDefaultsDoesNotCreateSettings(
            @Autowired UserOperations users, @Autowired JsonMapper json, @Autowired JdbcTemplate database)
            throws Exception {
        users.register("viewer", "Alice");
        for (String owner : List.of("group", "user")) {
            String endpoint = "/console/" + owner + "s/viewer/setting";
            ObjectNode body = readSettings(endpoint, owner, json);
            mvc.perform(put(endpoint).header("token", token)
                            .contentType(MediaType.APPLICATION_JSON).content(body.toString()))
                    .andExpect(status().isOk());
        }
        assertThat(database.queryForObject(
                "SELECT COUNT(*) FROM group_setting WHERE group_id = 'viewer'", Integer.class)).isZero();
        assertThat(database.queryForObject(
                "SELECT COUNT(*) FROM user_setting WHERE user_id = 'viewer'", Integer.class)).isZero();
    }

    @Test
    @Transactional
    void fullSettingsRequestsClearOmittedOrNullPrompts(
            @Autowired UserOperations users, @Autowired JsonMapper json) throws Exception {
        users.register("viewer", "Alice");
        for (String owner : List.of("group", "user")) {
            String endpoint = "/console/" + owner + "s/viewer/setting";
            String prompt = owner.equals("group") ? "aiPrompt" : "privateAiPrompt";
            ObjectNode body = readSettings(endpoint, owner, json);
            for (boolean omit : List.of(true, false)) {
                body.put(prompt, "custom");
                mvc.perform(put(endpoint).header("token", token)
                                .contentType(MediaType.APPLICATION_JSON).content(body.toString()))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$." + prompt).value("custom"));
                if (omit) {
                    body.remove(prompt);
                } else {
                    body.putNull(prompt);
                }
                mvc.perform(put(endpoint).header("token", token)
                                .contentType(MediaType.APPLICATION_JSON).content(body.toString()))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$." + prompt).value(""));
            }
        }
    }

    @Test
    @Transactional
    void groupSettingsKeepPublicFieldNamesAndRejectInvalidNumbers(@Autowired JsonMapper json) throws Exception {
        String endpoint = "/console/groups/room-a/setting";
        var response = mvc.perform(get(endpoint).header("token", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.groupId").value("room-a"))
                .andExpect(jsonPath("$.aiChatFrequency").value(0.001))
                .andReturn().getResponse();
        var body = json.readValue(response.getContentAsByteArray(), ObjectNode.class);
        body.remove("groupId");
        body.put("limitInterval", GroupSettings.MAX_LIMIT_INTERVAL_MINUTES);
        body.put("aiChatFrequency", 0.25);
        mvc.perform(put(endpoint).header("token", token)
                        .contentType(MediaType.APPLICATION_JSON).content(body.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.limitInterval").value(GroupSettings.MAX_LIMIT_INTERVAL_MINUTES))
                .andExpect(jsonPath("$.aiChatFrequency").value(0.25))
                .andExpect(jsonPath("$.aiAutoChatFrequency").doesNotExist());

        long overflow = Integer.MAX_VALUE + 1L;
        var invalid = Map.of("limitCapacity", overflow, "limitRefill", overflow,
                "limitInterval", GroupSettings.MAX_LIMIT_INTERVAL_MINUTES + 1L,
                "language", 99L, "limitScope", 99L, "aiEffort", 99L, "aiChatFrequency", 2L);
        for (var entry : invalid.entrySet()) {
            var request = body.deepCopy().put(entry.getKey(), entry.getValue());
            mvc.perform(put(endpoint).header("token", token)
                            .contentType(MediaType.APPLICATION_JSON).content(request.toString()))
                    .andExpect(status().isBadRequest());
        }
    }

    @Test
    @Transactional
    void privateSettingsRejectUnknownEffort(@Autowired UserOperations users) throws Exception {
        users.register("user-a", "Alice");
        mvc.perform(put("/console/users/user-a/setting").header("token", token)
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"privateAiEffort":99,"privateAiInjectionGuardEnabled":true,
                                 "privateAiEpisodicMemoryEnabled":false,"privateAiSemanticMemoryEnabled":false}
                                """))
                .andExpect(status().isBadRequest());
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
    void keywordRequestsKeepSeparateLimitsForNamesAndArguments(@Autowired Validator validator) {
        String keyword = "𠮷".repeat(64);
        for (var request : List.of(GroupKeywordCreate.class, GroupKeywordUpdate.class)) {
            assertThat(validator.validateValue(request, "keyword", keyword)).isEmpty();
            assertThat(validator.validateValue(request, "keyword", keyword + "x"))
                    .singleElement().satisfies(error ->
                            assertThat(error.getMessage()).isEqualTo("Keyword must not exceed 128 characters"));
            assertThat(validator.validateValue(request, "args", Collections.nCopies(50, "a".repeat(255)))).isEmpty();
            assertThat(validator.validateValue(request, "args", Collections.nCopies(51, "a"))).isNotEmpty();
            assertThat(validator.validateValue(request, "args", List.of("a".repeat(256)))).isNotEmpty();
        }
    }

    @Test
    @Transactional
    void keywordApiPreservesOrderAndClearsOmittedArguments(@Autowired JsonMapper json) throws Exception {
        String path = "/console/groups/keyword-api/keywords";
        String body = """
                {"keyword":"hi","cmd":"Echo"}
                """;
        var created = mvc.perform(post(path).header("token", token)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.args").isArray())
                .andExpect(jsonPath("$.args").isEmpty())
                .andExpect(jsonPath("$.enabled").value(true))
                .andReturn().getResponse();
        String url = path + "/" + json.readTree(created.getContentAsByteArray()).get("id").asLong();
        mvc.perform(post(path).header("token", token)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Keyword exists: hi"));

        var args = List.of("你好", "a\"b", "{userId}", "--room={groupId}");
        var update = new GroupKeywordUpdate("hi", "回响", args);
        mvc.perform(put(url).header("token", token)
                        .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(update)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cmd").value("回响"));
        mvc.perform(get(path).header("token", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].args", contains(args.toArray(String[]::new))));
        mvc.perform(put(url).header("token", token)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.args").isArray())
                .andExpect(jsonPath("$.args").isEmpty());
    }

    @Test
    @Transactional
    void keywordApiRejectsMalformedJsonAndInvalidArguments() throws Exception {
        String path = "/console/groups/invalid-args/keywords";
        for (String args : List.of("[", "{}", "\"text\"", "42", "[null]", "[\" \"]")) {
            String body = """
                    {"keyword":"hi","cmd":"Echo","args":%s}
                    """.formatted(args);
            mvc.perform(post(path).header("token", token)
                            .contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isBadRequest());
            mvc.perform(put(path + "/1").header("token", token)
                            .contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isBadRequest());
        }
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
    void disableRulesRemainRemovableAfterCommandUnregistration(@Autowired CmdRegistry registry) throws Exception {
        String group = "/console/groups/001/cmd-disables";
        String direct = "/console/users/001/cmd-disables";
        var command = new TemporaryCmd();
        registry.register(List.of(command));
        try {
            mvc.perform(post(group).header("token", token).contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"userId":"*","cmd":"临时别名","duration":"5m"}
                                    """))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.id").isNumber())
                    .andExpect(jsonPath("$.userId").value("*"))
                    .andExpect(jsonPath("$.cmd").value("Temporary"))
                    .andExpect(jsonPath("$.expiresAt").isString())
                    .andExpect(jsonPath("$.targetId").doesNotExist());
            mvc.perform(post(direct).header("token", token).contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"cmd":"temporary"}
                                    """))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.userId").value("001"))
                    .andExpect(jsonPath("$.cmd").value("Temporary"))
                    .andExpect(jsonPath("$.expiresAt").isEmpty());
        } finally {
            registry.unregister(List.of(command));
        }
        mvc.perform(get(group).header("token", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].cmd").value("Temporary"));
        mvc.perform(delete(group + "/Temporary").param("userId", "*").header("token", token))
                .andExpect(status().isNoContent());
        mvc.perform(get(direct).header("token", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].cmd").value("Temporary"));
        mvc.perform(delete(direct + "/Temporary").header("token", token))
                .andExpect(status().isNoContent());
    }

    @Test
    @Transactional
    void disableRulesRejectUnknownCommandsAndPrivateWildcards() throws Exception {
        mvc.perform(delete("/console/groups/001/cmd-disables/Echo").header("token", token))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/console/users/*/cmd-disables").header("token", token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"cmd\":\"Echo\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/console/groups/001/cmd-disables").header("token", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userId\":\"001\",\"cmd\":\"UnknownCommand\"}"))
                .andExpect(status().isBadRequest());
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
                .andExpect(jsonPath("$.paths['/console/plugins'].get.security[0]['console-token']").isArray())
                .andExpect(jsonPath("$.components.schemas.FileView.properties.userId.type")
                        .value(containsInAnyOrder("string", "null")))
                .andExpect(jsonPath("$.components.schemas.FileUpdate.properties.original.maxLength").value(256))
                .andExpect(jsonPath("$.components.schemas.FileUpdate.properties.description.maxLength").value(256))
                .andExpect(jsonPath("$.components.schemas.GroupKeywordCreate.properties.keyword.maxLength").value(128))
                .andExpect(jsonPath("$.components.schemas.GroupKeywordUpdate.properties.cmd.maxLength").value(128))
                .andExpect(jsonPath("$.components.schemas.GroupCmdDisableCreate.properties.cmd.maxLength").value(128))
                .andExpect(jsonPath("$.components.schemas.PrivateCmdDisableCreate.properties.cmd.maxLength").value(128))
                .andExpect(jsonPath("$.components.schemas.MessageSend.properties.chatId.maxLength").value(66))
                .andExpect(jsonPath("$.components.schemas.MessageView.properties.recordId.type").value("string"))
                .andExpect(jsonPath("$.paths['/console/messages/{recordId}/attachments'].get.parameters"
                        + "[?(@.name == 'chatId')].required").value(contains(true)))
                .andExpect(jsonPath("$.paths['/console/messages/{recordId}/attachments/{attachmentId}/content']"
                        + ".get.parameters[?(@.name == 'chatId')].required").value(contains(true)));
    }

    private ObjectNode readSettings(String endpoint, String owner, JsonMapper json) throws Exception {
        var response = mvc.perform(get(endpoint).header("token", token))
                .andExpect(status().isOk())
                .andReturn().getResponse();
        var body = json.readValue(response.getContentAsByteArray(), ObjectNode.class);
        body.remove(owner + "Id");
        return body;
    }

    @CmdMapping({"Temporary", "临时别名"})
    private static class TemporaryCmd implements Cmd {
    }
}
