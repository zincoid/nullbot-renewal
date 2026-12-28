package com.zincoid.nullbot.core.module.ai.model.openai;

import com.zincoid.nullbot.api.ai.message.AiMsg;
import com.zincoid.nullbot.api.ai.model.ModelRequest;
import com.zincoid.nullbot.api.ai.model.ModelResponse;
import com.zincoid.nullbot.api.ai.model.ModelUsage;
import com.zincoid.nullbot.api.ai.tool.ToolCall;
import com.zincoid.nullbot.api.ai.tool.ToolDefinition;
import com.zincoid.nullbot.api.exception.BotException;
import com.zincoid.nullbot.api.model.Effort;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OpenAiMappingTests {

    private final JsonMapper json = JsonMapper.builder().build();

    @Test
    void textChatOmitsToolsAndPreservesReasoningAndUsage() {
        List<AiMsg> messages = List.of(AiMsg.system("Be brief"), AiMsg.user("Hi"));
        ModelRequest request = ModelRequest.of(messages, Effort.HIGH, 512);
        JsonNode body = json.readTree(json.writeValueAsString(OpenAiRequest.from(request, "test")));

        assertThat(body).isEqualTo(json.readTree("""
                {"model":"test","messages":[{"role":"system","content":"Be brief"},{"role":"user","content":"Hi"}],
                 "stream":false,"temperature":1.0,"reasoning_effort":"high","max_tokens":512}
                """));
        OpenAiResponse response = json.readValue("""
                {"choices":[{"message":{"content":"Hello","reasoning_content":"brief"}}],
                 "usage":{"prompt_tokens":8,"completion_tokens":3}}
                """, OpenAiResponse.class);
        assertThat(response.toModelResponse())
                .isEqualTo(ModelResponse.text("Hello", "brief", new ModelUsage(8, 3)));
    }

    @Test
    void toolRoundTripKeepsArgumentsAsJsonTextAndParametersAsSchema() {
        ToolDefinition tool = ToolDefinition.builder("lookup", "Look up images")
                .addString("query", "Search term", true)
                .addInteger("limit", "Max results")
                .addBoolean("preview", "Include preview")
                .addEnum("size", "Image size", Set.of("small", "large"), true)
                .build();
        String arguments = "{\"query\":\"猫\",\"size\":\"small\"}";
        OpenAiResponse response = json.readValue("""
                {"choices":[{"message":{"reasoning_content":"search","tool_calls":[
                  {"id":"call-1","function":{"name":"lookup","arguments":%s}}
                ]}}]}
                """.formatted(json.writeValueAsString(arguments)), OpenAiResponse.class);
        ModelResponse result = response.toModelResponse();
        assertThat(result.toolCalls()).containsExactly(new ToolCall("call-1", "lookup", arguments));
        assertThat(result.usage()).isNull();

        List<AiMsg> messages = List.of(
                AiMsg.assistant(result.toolCalls()).withReasoning(result.reasoning()),
                AiMsg.tool("call-1", "Found"),
                AiMsg.user("alice", "Preview", List.of("https://example.org/image")));
        ModelRequest request = ModelRequest.of(messages, List.of(tool), null, 128);
        JsonNode body = json.readTree(json.writeValueAsString(OpenAiRequest.from(request, "test")));

        assertThat(body.at("/tools/0")).isEqualTo(json.readTree("""
                {"type":"function","function":{"name":"lookup","description":"Look up images","parameters":{
                  "type":"object","properties":{
                    "query":{"type":"string","description":"Search term"},
                    "limit":{"type":"integer","description":"Max results"},
                    "preview":{"type":"boolean","description":"Include preview"},
                    "size":{"type":"string","description":"Image size","enum":["large","small"]}},
                  "required":["query","size"]}}}
                """));
        assertThat(body.at("/messages/0/reasoning_content").asString()).isEqualTo("search");
        assertThat(body.at("/messages/0/tool_calls/0/id").asString()).isEqualTo("call-1");
        assertThat(body.at("/messages/0/tool_calls/0/function/arguments").asString()).isEqualTo(arguments);
        assertThat(body.at("/messages/1")).isEqualTo(json.readTree("""
                {"role":"tool","tool_call_id":"call-1","content":"Found"}
                """));
        assertThat(body.at("/messages/2")).isEqualTo(json.readTree("""
                {"role":"user","name":"alice","content":[{"type":"text","text":"Preview"},
                  {"type":"image_url","image_url":{"url":"https://example.org/image"}}]}
                """));
    }

    @Test
    void reasoningAloneIsNotACompletedAnswer() {
        OpenAiResponse response = json.readValue("""
                {"choices":[{"message":{"reasoning_content":"unfinished"}}]}
                """, OpenAiResponse.class);
        assertThatThrownBy(response::toModelResponse)
                .isInstanceOf(BotException.class)
                .hasMessageContaining("reasoning truncated");
    }
}
