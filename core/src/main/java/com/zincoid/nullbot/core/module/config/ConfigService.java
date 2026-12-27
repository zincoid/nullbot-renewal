package com.zincoid.nullbot.core.module.config;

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
import java.util.List;
import java.util.Objects;

/**
 * 管理全局配置的存储值和默认值。
 * <p>Manages stored and default values for global settings.</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ConfigService implements ConfigOperations {

    private final ConfigMapper configMapper;

    // ════ Plugin API ══════════════

    @Override
    public ConfigInfo get(String key) {
        Config entry = get(ConfigKey.require(key));
        if (entry == null) return null;
        return new ConfigInfo(entry.getKey(), entry.getValue(), entry.getDescription(), entry.getUpdatedAt());
    }

    @Override
    public String getString(String key) {
        return getString(ConfigKey.require(key));
    }

    @Override
    public int getInt(String key) {
        return getInt(ConfigKey.require(key));
    }

    @Override
    public void update(String key, String value) {
        update(ConfigKey.require(key), value);
    }

    @Override
    public void delete(String key) {
        delete(ConfigKey.require(key));
    }

    // ════ Configuration ═══════════

    public List<Config> storedEntries() {
        return configMapper.selectList(null);
    }

    public Config get(ConfigKey key) {
        if (key == null) throw BotException.invalid("Missing key: conf");
        return configMapper.selectOne(Wrappers.lambdaQuery(Config.class).eq(Config::getKey, key.getKey()));
    }

    public String getString(ConfigKey key) {
        Config config = get(key);
        return config == null || config.getValue() == null
                ? key.getDefaultValue()
                : config.getValue();
    }

    public int getInt(ConfigKey key) {
        return key.parseInt(getString(key));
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

    public void delete(ConfigKey key) {
        Config config = get(key);
        if (config == null) throw BotException.notFound("Config not found: " + key.getKey());
        configMapper.deleteById(config.getId());
        log.info("Config deleted: {}", key.getKey());
    }

    void initializeIfMissing(ConfigKey key) {
        if (configMapper.exists(Wrappers.lambdaQuery(Config.class).eq(Config::getKey, key.getKey()))) return;
        configMapper.insert(Config.builder()
                .key(key.getKey())
                .value(key.getDefaultValue())
                .description(key.getDescription())
                .updatedAt(LocalDateTime.now())
                .build());
        log.info("Config seeded: {}", key.getKey());
    }
}
