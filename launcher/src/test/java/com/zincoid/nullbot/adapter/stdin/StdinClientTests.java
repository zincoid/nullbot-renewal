package com.zincoid.nullbot.adapter.stdin;

import com.zincoid.nullbot.spi.model.MsgContent;
import com.zincoid.nullbot.spi.port.BotClient;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import org.springframework.util.ClassUtils;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 验证两次启动时生成的消息 ID 可写入同一份聊天历史。
 * <p>Checks that two stdin sessions can share the same message history.</p>
 */
@EnabledIf("stdinAvailable")
class StdinClientTests {

    private static final String CLIENT = "com.zincoid.nullbot.adapter.stdin.StdinClient";

    @Test
    void firstMessageIdsDifferAcrossSessions() throws ReflectiveOperationException {
        var constructor = Class.forName(CLIENT).asSubclass(BotClient.class).getConstructor();
        MsgContent ping = MsgContent.of("ping");
        BotClient first = constructor.newInstance();
        BotClient second = constructor.newInstance();

        String firstId = first.sendGroupMsg("100", ping);
        String secondId = second.sendGroupMsg("100", ping);

        assertThat(secondId).isNotEqualTo(firstId);
        assertThat(second.getMsg(secondId).content()).isEqualTo(ping);
    }

    // Launcher 每次只装配一个适配器。
    static boolean stdinAvailable() {
        return ClassUtils.isPresent(CLIENT, StdinClientTests.class.getClassLoader());
    }
}
