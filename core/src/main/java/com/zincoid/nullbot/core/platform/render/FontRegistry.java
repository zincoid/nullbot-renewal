package com.zincoid.nullbot.core.platform.render;

import com.zincoid.nullbot.api.exception.BotException;
import com.zincoid.nullbot.api.render.layout.SvgText;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.awt.Font;
import java.awt.FontFormatException;
import java.awt.GraphicsEnvironment;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Map;

/**
 * 将内置和插件提供的字体注册到 Java2D。
 * <p>Registers bundled and plugin fonts with Java2D.</p>
 */
@Slf4j
@Component
public class FontRegistry {

    private static final Map<String, String> FONTS = Map.of(
            SvgText.DEFAULT_FONT_FAMILY, "fonts/JetBrainsMapleMonoNF-Regular.ttf",
            SvgText.EMOJI_FONT_FAMILY, "fonts/NotoEmoji-VariableFont_wght.ttf"
    );

    /**
     * 启动时注册内置的等宽字体和表情字体。
     * <p>Registers the bundled monospace and emoji fonts at startup.</p>
     */
    @PostConstruct
    public void register() {
        GraphicsEnvironment env = GraphicsEnvironment.getLocalGraphicsEnvironment();
        FONTS.forEach((name, resource) -> register(env, name, resource));
    }

    /**
     * 把 TTF/OTF 字体字节注册到 Java2D 全局环境。
     * <p>Registers TTF/OTF font bytes with the global Java2D environment.</p>
     *
     * @param font the font bytes
     * @return the result of Java2D font registration
     */
    public static boolean register(byte[] font) {
        if (font == null || font.length == 0) throw BotException.invalid("Missing key: font");
        try {
            Font awtFont = Font.createFont(Font.TRUETYPE_FONT, new ByteArrayInputStream(font));
            return register(GraphicsEnvironment.getLocalGraphicsEnvironment(),
                    awtFont, awtFont.getFamily(), null);
        } catch (IOException | FontFormatException e) {
            throw BotException.internal("Failed to register font", e);
        }
    }

    private static void register(GraphicsEnvironment env, String name, String resource) {
        try (InputStream in = FontRegistry.class.getClassLoader().getResourceAsStream(resource)) {
            if (in == null) throw BotException.notFound("Font not found: " + resource);
            Font font = Font.createFont(Font.TRUETYPE_FONT, in);
            register(env, font, name, resource);
        } catch (IOException | FontFormatException e) {
            throw BotException.internal("Failed to register font: " + resource, e);
        }
    }

    private static boolean register(GraphicsEnvironment env, Font font, String name, String resource) {
        boolean added = env.registerFont(font);
        if (!added) {
            log.debug("Font already registered: {}", name);
            return false;
        }
        if (resource == null) {
            log.debug("Font registered: {}", name);
        } else {
            log.debug("Font registered: {} ({})", name, resource);
        }
        return true;
    }
}
