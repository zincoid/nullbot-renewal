package com.zincoid.nullbot.plugin.query.config;

import com.zincoid.nullbot.api.PluginConfigProperties;

import java.time.Duration;

/**
 * 查询插件配置：从插件 config.properties 读取。
 * <p>Query plugin configuration read from the plugin config.properties.</p>
 *
 * @param aaApiKey       the Artificial Analysis API key
 * @param sauceNaoApiKey the SauceNAO API key
 * @param aaCacheTtl     the AA cache lifetime
 * @param prtsCacheTtl   the PRTS cache lifetime
 * @param userAgent      the HTTP user agent
 */
public record QueryConfig(
        String aaApiKey,
        String sauceNaoApiKey,
        Duration aaCacheTtl,
        Duration prtsCacheTtl,
        String userAgent
) {

    private static final Duration DEFAULT_CACHE_TTL = Duration.ofMinutes(10);

    /**
     * 从原始配置构建查询插件配置。
     * <p>Builds the query plugin configuration from raw config values.</p>
     *
     * @param properties the plugin config properties
     * @return the configuration
     */
    public static QueryConfig load(PluginConfigProperties properties) {
        String userAgent = properties.get("http.user-agent", "NullBot-Query/1.0");
        return new QueryConfig(
                properties.get("aa.api-key", ""),
                properties.get("saucenao.api-key", ""),
                properties.getDurationSeconds("aa.cache-ttl", DEFAULT_CACHE_TTL, 30, Long.MAX_VALUE),
                properties.getDurationSeconds("prts.cache-ttl", DEFAULT_CACHE_TTL, 30, Long.MAX_VALUE),
                userAgent.isBlank() ? "NullBot-Query/1.0" : userAgent
        );
    }
}
