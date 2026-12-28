package com.zincoid.nullbot.console.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * 定时发送心跳以维持控制台日志的 SSE 连接。
 * <p>Enables scheduled heartbeats for the console log stream.</p>
 */
@Configuration
@EnableScheduling
public class LogStreamConfiguration {
}
