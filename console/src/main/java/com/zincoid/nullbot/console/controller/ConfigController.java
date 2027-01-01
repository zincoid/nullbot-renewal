package com.zincoid.nullbot.console.controller;

import com.zincoid.nullbot.api.exception.BotException;
import com.zincoid.nullbot.console.dto.ConfigUpdate;
import com.zincoid.nullbot.console.dto.ConfigView;
import com.zincoid.nullbot.core.module.config.ConfigKey;
import com.zincoid.nullbot.core.module.config.ConfigService;
import com.zincoid.nullbot.core.platform.persistence.po.Config;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

/**
 * 查询配置的有效值，支持更新和恢复默认值。
 * <p>Lists effective settings and supports updates and resets to defaults.</p>
 */
@RestController
@RequestMapping("/console/config")
@SecurityRequirement(name = "console-token")
@RequiredArgsConstructor
public class ConfigController {

    private final ConfigService configService;

    // ════ Query ═══════════════════

    /**
     * 列出所有配置项。
     * <p>Lists all configuration entries.</p>
     *
     * @return the configuration entries
     */
    @GetMapping
    public List<ConfigView> list() {
        Map<String, Config> stored = configService.storedEntries();
        return Arrays.stream(ConfigKey.values())
                .map(configKey -> ConfigView.of(configKey, stored.get(configKey.getKey())))
                .toList();
    }

    /**
     * 查询单个配置项。
     * <p>Returns one configuration entry.</p>
     *
     * @param key the configuration key or enum name
     * @return the configuration entry
     */
    @GetMapping("/{key}")
    public ConfigView get(@PathVariable String key) {
        return view(requireKey(key));
    }

    // ════ Update ══════════════════

    /**
     * 更新配置项的值。
     * <p>Updates the value of a configuration entry.</p>
     *
     * @param key  the configuration key or enum name
     * @param body the new value
     * @return the updated configuration entry
     */
    @PutMapping("/{key}")
    public ConfigView update(@PathVariable String key, @Valid @RequestBody ConfigUpdate body) {
        ConfigKey configKey = requireKey(key);
        configService.update(configKey, body.value());
        return view(configKey);
    }

    /**
     * 恢复配置项的默认值。
     * <p>Restores the default value of a configuration entry.</p>
     *
     * @param key the configuration key or enum name
     * @return the restored configuration entry
     */
    @PostMapping("/{key}/reset")
    public ConfigView reset(@PathVariable String key) {
        ConfigKey configKey = requireKey(key);
        configService.update(configKey, configKey.getDefaultValue());
        return view(configKey);
    }

    // ════ Helpers ═════════════════

    private ConfigView view(ConfigKey configKey) {
        return ConfigView.of(configKey, configService.get(configKey));
    }

    private static ConfigKey requireKey(String raw) {
        ConfigKey key = ConfigKey.find(raw);
        if (key == null) throw BotException.notFound("Unknown config key: " + raw);
        return key;
    }
}
