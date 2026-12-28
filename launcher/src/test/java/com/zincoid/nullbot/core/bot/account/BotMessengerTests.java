package com.zincoid.nullbot.core.bot.account;

import com.zincoid.nullbot.api.exception.BotException;
import com.zincoid.nullbot.core.module.content.MessageService;
import com.zincoid.nullbot.core.platform.persistence.enums.MessageRole;
import com.zincoid.nullbot.spi.model.MsgContent;
import com.zincoid.nullbot.spi.port.BotClient;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class BotMessengerTests {

    @Autowired
    private BotMessenger messenger;
    @Autowired
    private MessageService messages;

    private final List<String> targets = new ArrayList<>();
    private final BotSessionHolder.Session session = new BotSessionHolder.Session("bot", new BotClient() {
        @Override
        public String sendGroupMsg(String groupId, MsgContent content) {
            targets.add("group " + groupId);
            return "group-reply";
        }

        @Override
        public String sendPrivateMsg(String userId, MsgContent content) {
            targets.add("user " + userId);
            return " ";
        }
    });

    @Test
    void groupHistoryKeepsReasoningButOmitsMediaPayloads() {
        var content = MsgContent.builder().at("u").text(" hi ").imageBase64(new byte[]{1, 2, 3}).build();
        var result = messenger.send(session, "g:room", content, "notes");

        assertThat(targets).containsExactly("group room");
        assertThat(result.stored()).isTrue();
        var message = messages.find(result.messageId());
        assertThat(message.getChatId()).isEqualTo("g:room");
        assertThat(message.getUserId()).isEqualTo("bot");
        assertThat(message.getRole()).isEqualTo(MessageRole.ASSISTANT);
        assertThat(message.getContent()).isEqualTo("@u hi (sent image)");
        assertThat(message.getReasoning()).isEqualTo("notes");
    }

    @Test
    void missingReceiptDoesNotCreateHistoryOrRetry() {
        var result = messenger.send(session, "p:friend", MsgContent.of("hi"), null);

        assertThat(targets).containsExactly("user friend");
        assertThat(result).isEqualTo(new BotMessenger.Delivery(null, false));
        assertThat(messages.window("p:friend")).isEmpty();
    }

    @Test
    void invalidChatAndOfflineAccountDoNotSend() {
        assertThatThrownBy(() -> messenger.send(session, "g:", MsgContent.of("hi"), null))
                .isInstanceOf(BotException.class).hasMessageContaining("Unknown chat");
        assertThatThrownBy(() -> messenger.send(null, "p:friend", MsgContent.of("hi"), null))
                .isInstanceOf(BotException.class).hasMessageContaining("Bot offline");
        assertThat(targets).isEmpty();
    }
}
