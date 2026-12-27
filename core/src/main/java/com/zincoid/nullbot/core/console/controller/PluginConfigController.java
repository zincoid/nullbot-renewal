package com.zincoid.nullbot.core.console.controller;

import com.zincoid.nullbot.core.console.dto.PluginConfigUpdate;
import com.zincoid.nullbot.core.console.dto.PluginConfigView;
import com.zincoid.nullbot.core.console.service.PluginConfigService;
import com.zincoid.nullbot.core.console.util.ConsoleValidation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 通过控制台读取和保存插件数据目录中的 {@code config.properties}。
 * <p>Reads and saves a plugin's {@code config.properties} file through the console.</p>
 */
@RestController
@RequestMapping("/console/plugins/{jar}/config")
@SecurityRequirement(name = "console-token")
@RequiredArgsConstructor
public class PluginConfigController {

    private final PluginConfigService configService;

    /**
     * 读取插件配置文件。
     * <p>Reads the plugin configuration file.</p>
     *
     * @param jar the plugin jar filename
     * @return the config content and whether the file exists
     */
    @GetMapping
    public PluginConfigView get(@PathVariable String jar) {
        return configService.read(ConsoleValidation.pluginJar(jar));
    }

    /**
     * 保存插件配置文件。
     * <p>Saves the plugin configuration file.</p>
     *
     * @param jar     the plugin jar filename
     * @param request the config content
     * @return the saved config view
     */
    @PutMapping
    public PluginConfigView save(@PathVariable String jar,
                                 @RequestBody PluginConfigUpdate request) {
        return configService.write(ConsoleValidation.pluginJar(jar),
                request == null ? null : request.content());
    }
}
