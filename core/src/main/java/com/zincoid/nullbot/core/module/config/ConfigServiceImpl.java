package com.zincoid.nullbot.core.module.config;

import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.zincoid.nullbot.api.exception.BotException;
import com.zincoid.nullbot.api.model.ConfigInfo;
import com.zincoid.nullbot.core.platform.persistence.mapper.ConfigMapper;
import com.zincoid.nullbot.core.platform.persistence.po.Config;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.Objects;

/**
 * {@link ConfigService} 的默认实现。
 * <p>Default implementation of {@link ConfigService}.</p>
 */
@Slf4j
@Service
public class ConfigServiceImpl extends ServiceImpl<ConfigMapper, Config> implements ConfigService {

    // ════ Plugin API ══════════════

    @Override
    public ConfigInfo get(String key) {
        Config entry = get(Conf.require(key));
        if (entry == null) return null;
        return new ConfigInfo(entry.getKey(), entry.getValue(), entry.getDescription(), entry.getUpdatedAt());
    }

    @Override
    public String getString(String key) {
        return getString(Conf.require(key));
    }

    @Override
    public int getInt(String key) {
        return getInt(Conf.require(key));
    }

    @Override
    public void update(String key, String value) {
        update(Conf.require(key), value);
    }

    @Override
    public void delete(String key) {
        delete(Conf.require(key));
    }

    // ════ Get ═════════════════════

    @Override
    public Config get(Conf conf) {
        if (conf == null) throw BotException.invalid("Missing key: conf");
        return lambdaQuery().eq(Config::getKey, conf.getKey()).one();
    }

    @Override
    public String getString(Conf conf) {
        Config config = get(conf);
        return config == null || config.getValue() == null
                ? conf.getDefaultValue()
                : config.getValue();
    }

    @Override
    public int getInt(Conf conf) {
        return conf.parseInt(getString(conf));
    }

    // ════ Update ══════════════════

    @Override
    public void update(Conf conf, String value) {
        Config config = get(conf);
        if (config == null) throw BotException.notFound("Config not found: " + conf.getKey());
        value = conf.normalize(value);
        if (Objects.equals(value, config.getValue())) return;
        lambdaUpdate()
                .eq(Config::getKey, conf.getKey())
                .set(Config::getValue, value)
                .set(Config::getUpdatedAt, LocalDateTime.now())
                .update();
        log.info("Config updated: {}", conf.getKey());
    }

    // ════ Delete ══════════════════

    @Override
    public void delete(Conf conf) {
        Config config = get(conf);
        if (config == null) throw BotException.notFound("Config not found: " + conf.getKey());
        removeById(config.getId());
        log.info("Config deleted: {}", conf.getKey());
    }
}
