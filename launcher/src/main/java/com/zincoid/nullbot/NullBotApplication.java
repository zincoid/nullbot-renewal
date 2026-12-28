package com.zincoid.nullbot;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/**
 * 启动 NullBot 并扫描各模块的配置属性。
 * <p>Starts NullBot and discovers configuration properties across modules.</p>
 */
@SpringBootApplication
@ConfigurationPropertiesScan
public class NullBotApplication {

    static void main(String[] args) {
        SpringApplication.run(NullBotApplication.class, args);
    }
}
