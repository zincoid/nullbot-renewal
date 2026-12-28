package com.zincoid.nullbot.core.module.ai.context;

import com.zincoid.nullbot.api.ai.message.AiMsg;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 将文本上下文合并为系统提示词，并把图片按描述分组添加到历史消息之后。
 * <p>Combines text into a system prompt and appends images grouped by description after the history.</p>
 */
@Component
public class ChatContextBuilder {

    /**
     * 组装本次对话的模型消息：系统提示词、历史消息与附带的图片。
     * <p>Builds the model messages of the conversation: system prompt, history, and attached images.</p>
     *
     * @param history the conversation history
     * @param context the context packets
     * @return the model messages, mutable for the tool loop
     */
    public List<AiMsg> build(List<AiMsg> history, List<ContextPacket> context) {
        List<AiMsg> messages = new ArrayList<>();
        AiMsg system = system(context);
        if (system != null) {
            messages.add(system);
        }
        messages.addAll(history);
        messages.addAll(images(context));
        return messages;
    }

    private static AiMsg system(List<ContextPacket> packets) {
        String text = packets.stream()
                .filter(TextPacket.class::isInstance)
                .map(TextPacket.class::cast)
                .map(TextPacket::text)
                .filter(value -> value != null && !value.isBlank())
                .collect(Collectors.joining("\n\n"));
        return text.isBlank() ? null : AiMsg.system(text);
    }

    /**
     * 按描述分组，把图片信息包转换为用户消息。
     * <p>Groups image packets by description and converts them into user messages.</p>
     *
     * @param packets the context packets
     * @return the user messages carrying the images
     */
    private static List<AiMsg> images(List<ContextPacket> packets) {
        Map<String, List<String>> groups = new LinkedHashMap<>();
        for (ContextPacket packet : packets) {
            if (!(packet instanceof ImagePacket(String url, String description))) continue;
            if (url == null || url.isBlank()) continue;
            groups.computeIfAbsent(description, _ -> new ArrayList<>())
                    .add(url);
        }
        List<AiMsg> messages = new ArrayList<>();
        groups.forEach((description, urls) ->
                messages.add(AiMsg.user(null, description, urls)));
        return messages;
    }
}
