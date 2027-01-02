package com.zincoid.nullbot.adapter.stdin;

import com.zincoid.nullbot.spi.port.BotLifecycle;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Stdin 生命周期监听器：在适配器启动和关闭时分别报告账号上线和下线。
 * <p>Stdin lifecycle listener: reports the bot as online at startup and offline at shutdown.
 */
@Component
@RequiredArgsConstructor
public class StdinLifecycleListener {

    private final BotLifecycle lifecycle;
    private final StdinClient client;

    @PostConstruct
    void start() {
        lifecycle.online(StdinClient.SELF_ID, client);
    }

    @PreDestroy
    void stop() {
        lifecycle.offline(StdinClient.SELF_ID);
    }
}
