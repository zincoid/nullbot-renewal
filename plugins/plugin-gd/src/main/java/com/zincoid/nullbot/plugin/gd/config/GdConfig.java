package com.zincoid.nullbot.plugin.gd.config;

import com.zincoid.nullbot.api.PluginConfigProperties;

import java.time.Duration;

/**
 * 读取 GD 插件的网络、缓存与评分配置。
 * <p>Reads network, cache and scoring settings for the GD plugin.</p>
 *
 * @param userAgent       the HTTP user agent
 * @param gddlBase        the GDDL API base URL
 * @param gddlAvatarBase  the GDDL avatar CDN base URL
 * @param thumbnailBase   the thumbnail service base URL
 * @param connectTimeout  the HTTP connection timeout
 * @param requestTimeout  the HTTP request timeout
 * @param retries         the number of HTTP retries after the first attempt
 * @param proxy           the optional HTTP proxy in host:port format
 * @param cacheTtl        the cache lifetime for GDDL data and thumbnails
 * @param tierCacheTtl    the cache lifetime for rated GDDL levels
 * @param unratedCacheTtl the cache lifetime for unrated or missing GDDL levels
 * @param tierExponent    the exponent applied to the GDDL tier in the B20 formula
 */
public record GdConfig(
        String userAgent,
        String gddlBase,
        String gddlAvatarBase,
        String thumbnailBase,
        Duration connectTimeout,
        Duration requestTimeout,
        int retries,
        String proxy,
        Duration cacheTtl,
        Duration tierCacheTtl,
        Duration unratedCacheTtl,
        double tierExponent
) {

    private static final Duration DEFAULT_CONNECT_TIMEOUT = Duration.ofSeconds(8);
    private static final Duration DEFAULT_REQUEST_TIMEOUT = Duration.ofSeconds(15);
    private static final int DEFAULT_RETRIES = 1;
    private static final Duration DEFAULT_CACHE_TTL = Duration.ofMinutes(10);
    private static final Duration DEFAULT_TIER_CACHE_TTL = Duration.ofHours(24);
    private static final Duration DEFAULT_UNRATED_CACHE_TTL = Duration.ofHours(1);
    private static final double DEFAULT_TIER_EXPONENT = 1.5;
    private static final String DEFAULT_GDDL_BASE = "https://gdladder.com/api";
    private static final String DEFAULT_GDDL_AVATAR_BASE = "https://cdn.gdladder.com/avatars/";
    private static final String DEFAULT_THUMBNAIL_BASE = "https://levelthumbs.prevter.me/thumbnail/";

    /**
     * 从原始配置构建 GD 插件配置。
     * <p>Builds the GD plugin configuration from raw config values.</p>
     *
     * @param properties the plugin config properties
     * @return the configuration
     */
    public static GdConfig load(PluginConfigProperties properties) {
        String userAgent = properties.get("http.user-agent", "NullBot-GD/1.0");
        String gddlBase = properties.get("gddl.api-base", DEFAULT_GDDL_BASE);
        String gddlAvatarBase = properties.get("gddl.avatar-base", DEFAULT_GDDL_AVATAR_BASE);
        String thumbnailBase = properties.get("thumbnail.base", DEFAULT_THUMBNAIL_BASE);
        Duration connectTimeout = properties.getDurationSeconds("http.connect-timeout",
                DEFAULT_CONNECT_TIMEOUT, 1, 120);
        Duration requestTimeout = properties.getDurationSeconds("http.request-timeout",
                DEFAULT_REQUEST_TIMEOUT, 1, 300);
        int retries = properties.getInt("http.retries", DEFAULT_RETRIES);
        String proxy = properties.get("http.proxy", "").trim();
        Duration cacheTtl = properties.getDurationSeconds("cache-ttl", DEFAULT_CACHE_TTL, 30, Long.MAX_VALUE);
        Duration tierCacheTtl = properties.getDurationSeconds("gddl.tier-cache-ttl",
                DEFAULT_TIER_CACHE_TTL, 60, Duration.ofDays(30).toSeconds());
        Duration unratedCacheTtl = properties.getDurationSeconds("gddl.unrated-cache-ttl",
                DEFAULT_UNRATED_CACHE_TTL, 60, Duration.ofDays(7).toSeconds());
        double tierExponent = properties.getDouble("score.tier-exponent", DEFAULT_TIER_EXPONENT);
        return new GdConfig(
                userAgent.isBlank() ? "NullBot-GD/1.0" : userAgent,
                trimSlash(gddlBase, DEFAULT_GDDL_BASE),
                ensureSlash(gddlAvatarBase, DEFAULT_GDDL_AVATAR_BASE),
                ensureSlash(thumbnailBase, DEFAULT_THUMBNAIL_BASE),
                connectTimeout,
                requestTimeout,
                retries >= 0 && retries <= 5 ? retries : DEFAULT_RETRIES,
                proxy,
                cacheTtl,
                tierCacheTtl,
                unratedCacheTtl,
                tierExponent >= 1.0 && tierExponent <= 3.0 ? tierExponent : DEFAULT_TIER_EXPONENT
        );
    }

    private static String trimSlash(String raw, String fallback) {
        String value = raw == null ? "" : raw.trim();
        while (value.endsWith("/")) {
            value = value.substring(0, value.length() - 1);
        }
        return value.isEmpty() ? fallback : value;
    }

    private static String ensureSlash(String raw, String fallback) {
        String value = raw == null ? "" : raw.trim();
        if (value.isEmpty()) {
            value = fallback;
        }
        return value.endsWith("/") ? value : value + "/";
    }
}
