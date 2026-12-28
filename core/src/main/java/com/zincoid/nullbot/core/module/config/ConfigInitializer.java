package com.zincoid.nullbot.core.module.config;

import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.NonNull;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/**
 * 启动时为缺失的配置项写入默认值。
 * <p>Seeds missing configuration entries with their default values at startup.</p>
 */
@Component
@RequiredArgsConstructor
public class ConfigInitializer implements ApplicationRunner {

    private final ConfigService configService;

    @Override
    public void run(@NonNull ApplicationArguments args) {
        for (ConfigKey key : ConfigKey.values()) {
            configService.initializeIfMissing(key);
        }
    }
}
