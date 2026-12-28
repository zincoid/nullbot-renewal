package com.zincoid.nullbot.core.module.config;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.zincoid.nullbot.api.exception.BotException;
import com.zincoid.nullbot.api.model.ConfigInfo;
import com.zincoid.nullbot.api.service.ConfigOperations;
import com.zincoid.nullbot.core.platform.persistence.mapper.ConfigMapper;
import com.zincoid.nullbot.core.platform.persistence.po.Config;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 管理全局配置的存储值和默认值。
 * <p>Manages stored and default values for global settings.</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ConfigService implements ConfigOperations {

    private final ConfigMapper configMapper;

    // ════ Read ════════════════════

    /**
     * 按键索引已存储的配置，不补入缺失的默认项。
     * <p>Indexes stored settings by key without adding defaults for absent rows.</p>
     *
     * @return stored entries keyed by configuration name
     */
    public Map<String, Config> storedEntries() {
        return configMapper.selectList(null).stream()
                .collect(Collectors.toMap(Config::getKey, Function.identity()));
    }

    @Override
    public ConfigInfo get(String key) {
        Config entry = get(ConfigKey.require(key));
        if (entry == null) return null;
        return new ConfigInfo(entry.getKey(), entry.getValue(), entry.getDescription(), entry.getUpdatedAt());
    }

    public Config get(ConfigKey key) {
        return configMapper.selectOne(byKey(key));
    }

    @Override
    public String getString(String key) {
        return getString(ConfigKey.require(key));
    }

    public String getString(ConfigKey key) {
        return key.valueOrDefault(get(key));
    }

    @Override
    public int getInt(String key) {
        return getInt(ConfigKey.require(key));
    }

    public int getInt(ConfigKey key) {
        return key.parseInt(getString(key));
    }

    // ════ Write ═══════════════════

    @Override
    public void update(String key, String value) {
        update(ConfigKey.require(key), value);
    }

    public void update(ConfigKey key, String value) {
        Config config = get(key);
        if (config == null) throw BotException.notFound("Config not found: " + key.getKey());
        value = key.normalize(value);
        if (Objects.equals(value, config.getValue())) return;
        configMapper.update(Wrappers.lambdaUpdate(Config.class)
                .eq(Config::getKey, key.getKey())
                .set(Config::getValue, value)
                .set(Config::getUpdatedAt, LocalDateTime.now()));
        log.info("Config updated: {}", key.getKey());
    }

    @Override
    public void delete(String key) {
        delete(ConfigKey.require(key));
    }

    public void delete(ConfigKey key) {
        if (configMapper.delete(byKey(key)) == 0) {
            throw BotException.notFound("Config not found: " + key.getKey());
        }
        log.info("Config deleted: {}", key.getKey());
    }

    void initializeIfMissing(ConfigKey key) {
        if (configMapper.exists(byKey(key))) return;
        configMapper.insert(Config.builder()
                .key(key.getKey())
                .value(key.getDefaultValue())
                .description(key.getDescription())
                .updatedAt(LocalDateTime.now())
                .build());
        log.info("Config seeded: {}", key.getKey());
    }

    private static LambdaQueryWrapper<Config> byKey(ConfigKey key) {
        if (key == null) throw BotException.invalid("Missing key: conf");
        return Wrappers.lambdaQuery(Config.class).eq(Config::getKey, key.getKey());
    }
}
