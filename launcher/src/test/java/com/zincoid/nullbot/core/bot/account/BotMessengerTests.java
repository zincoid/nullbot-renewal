package com.zincoid.nullbot.core.bot.account;

import com.zincoid.nullbot.api.exception.BotException;
import com.zincoid.nullbot.core.module.content.MessageService;
import com.zincoid.nullbot.core.platform.persistence.enums.ChatType;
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
        String target = "x".repeat(64);
        var result = messenger.send(session, "g:" + target, content, "notes");

        assertThat(targets).containsExactly("group " + target);
        assertThat(result.stored()).isTrue();
        var message = messages.find("g:" + target, result.messageId());
        assertThat(message.getChatType()).isEqualTo(ChatType.GROUP);
        assertThat(message.getTargetId()).isEqualTo(target);
        assertThat(message.getSenderId()).isEqualTo("bot");
        assertThat(message.getRole()).isEqualTo(MessageRole.ASSISTANT);
        assertThat(message.getContent()).isEqualTo("@u hi (sent image)");
        assertThat(message.getReasoning()).isEqualTo("notes");
    }

    @Test
    void conflictingReceiptDoesNotResendOrReplaceHistory() {
        messenger.send(session, "g:room", MsgContent.of("first"), null);
        var result = messenger.send(session, "g:room", MsgContent.of("second"), null);

        assertThat(result).isEqualTo(new BotMessenger.Delivery("group-reply", false));
        assertThat(targets).containsExactly("group room", "group room");
        assertThat(messages.find("g:room", "group-reply").getContent()).isEqualTo("first");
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
        assertThatThrownBy(() -> messenger.send(session, "p:" + "x".repeat(65), MsgContent.of("hi"), null))
                .isInstanceOf(BotException.class);
        assertThatThrownBy(() -> messenger.send(null, "p:friend", MsgContent.of("hi"), null))
                .isInstanceOf(BotException.class).hasMessageContaining("Bot offline");
        assertThat(targets).isEmpty();
    }
}
