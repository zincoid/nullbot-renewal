package com.zincoid.nullbot.adapter.stdin;

import com.zincoid.nullbot.spi.model.MsgContent;
import com.zincoid.nullbot.spi.port.BotClient;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import org.springframework.util.ClassUtils;

import static org.assertj.core.api.Assertions.assertThat;

@EnabledIf("stdinAvailable")
class StdinClientTests {

    private static final String CLIENT = "com.zincoid.nullbot.adapter.stdin.StdinClient";

    @Test
    void firstMessageIdsDifferAcrossSessions() throws ReflectiveOperationException {
        MsgContent ping = MsgContent.of("ping");
        BotClient first = newClient();
        BotClient second = newClient();

        String firstId = first.sendGroupMsg("100", ping);
        String secondId = second.sendGroupMsg("100", ping);

        assertThat(secondId).isNotEqualTo(firstId);
        assertThat(second.getMsg(secondId).content()).isEqualTo(ping);
    }

    @Test
    void testUserHasTheSameNicknameInProfileAndGroup() throws ReflectiveOperationException {
        BotClient client = newClient();
        var user = client.getUserInfo("2");

        assertThat(user.nickname()).isEqualTo("tester");
        assertThat(client.getGroupMembers("100")).contains(user);
    }

    static boolean stdinAvailable() {
        // The launcher includes only one adapter at a time
        return ClassUtils.isPresent(CLIENT, StdinClientTests.class.getClassLoader());
    }

    private static BotClient newClient() throws ReflectiveOperationException {
        return Class.forName(CLIENT).asSubclass(BotClient.class).getConstructor().newInstance();
    }
}
