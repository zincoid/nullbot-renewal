package com.zincoid.nullbot.core.module.render;

import com.zincoid.nullbot.api.render.layout.SvgText;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Font;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Locale;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
class JteSvgRendererTests {

    @Test
    void bundledFontsCoverChineseAndEmojiAndMatchTheLayoutDefaults() {
        Font text = new Font(SvgText.DEFAULT_FONT_FAMILY, Font.PLAIN, 16);
        Font emoji = new Font(SvgText.EMOJI_FONT_FAMILY, Font.PLAIN, 16);
        assertThat(text.getFamily(Locale.ENGLISH)).isEqualTo(SvgText.DEFAULT_FONT_FAMILY);
        assertThat(emoji.getFamily(Locale.ENGLISH)).isEqualTo(SvgText.EMOJI_FONT_FAMILY);
        assertThat(text.canDisplay('中')).isTrue();
        assertThat(emoji.canDisplay(0x1F600)).isTrue();

        double width = SvgText.width("中文…", 16);
        assertThat(SvgText.fit("中文测试文本", width, 16)).isEqualTo("中文…");
        assertThat(SvgText.fit("中文", width, 16)).isEqualTo("中文");
    }

    @Test
    void rasterizesRawSvgAndPrecompiledHostTemplate(@Autowired JteSvgRenderer renderer) throws IOException {
        byte[] raw = renderer.svg("""
                <svg xmlns="http://www.w3.org/2000/svg" width="12" height="8">
                    <rect width="12" height="8" fill="#336699"/>
                </svg>
                """);
        BufferedImage swatch = ImageIO.read(new ByteArrayInputStream(raw));
        assertThat(swatch.getRGB(6, 4)).isEqualTo(new Color(0x336699).getRGB());

        byte[] card = renderer.template("usage.jte", Map.of("avatar", "", "user", "测试", "times", "0000042"));
        BufferedImage image = ImageIO.read(new ByteArrayInputStream(card));
        assertThat(image.getWidth()).isEqualTo(840);
        assertThat(image.getHeight()).isEqualTo(480);
    }
}
