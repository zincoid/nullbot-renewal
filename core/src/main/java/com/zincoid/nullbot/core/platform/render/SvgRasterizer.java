package com.zincoid.nullbot.core.platform.render;

import com.zincoid.nullbot.api.exception.BotException;
import io.brunoborges.jairosvg.JairoSVG;
import org.springframework.stereotype.Component;

import java.awt.RenderingHints;

/**
 * 串行调用 JairoSVG，将 SVG 转为 PNG 并保护底层共享缓存。
 * <p>Serializes SVG to PNG conversion to protect JairoSVG’s shared caches.</p>
 */
@Component
public class SvgRasterizer {

    /**
     * 将 SVG 文本渲染为 PNG 字节。
     * <p>Rasterizes an SVG document into PNG bytes.</p>
     *
     * @param svg the nonblank SVG source
     * @return the encoded PNG image
     * @throws BotException if the input is blank or rendering fails
     */
    public synchronized byte[] png(String svg) {
        if (svg == null || svg.isBlank()) throw BotException.invalid("Missing key: svg");
        try {
            // 保留小数精度，避免等宽字符的步进宽度因取整出现偏差。
            return JairoSVG.builder()
                    .renderingHint(RenderingHints.KEY_FRACTIONALMETRICS,
                            RenderingHints.VALUE_FRACTIONALMETRICS_ON)
                    .fromString(svg)
                    .toPng();
        } catch (Exception e) {
            throw BotException.internal("Failed to rasterize SVG", e);
        }
    }
}
