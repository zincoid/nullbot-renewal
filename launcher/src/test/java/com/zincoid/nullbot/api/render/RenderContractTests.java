package com.zincoid.nullbot.api.render;

import com.zincoid.nullbot.api.exception.BotException;
import com.zincoid.nullbot.api.render.layout.SvgAlign;
import com.zincoid.nullbot.api.render.layout.SvgCell;
import com.zincoid.nullbot.api.render.layout.SvgColumn;
import com.zincoid.nullbot.api.render.layout.SvgLine;
import com.zincoid.nullbot.api.render.layout.SvgPositionedLine;
import com.zincoid.nullbot.api.render.layout.SvgTable;
import com.zincoid.nullbot.api.render.layout.SvgText;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Base64;
import java.util.List;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;

class RenderContractTests {

    @Test
    void malformedImagesKeepTheLastDecoderDetailForCommandReplies() {
        String payload = "AA+!";
        Throwable expected = catchThrowable(() -> Base64.getUrlDecoder().decode(payload));

        assertThatThrownBy(() -> ImageData.decodeBase64(payload))
                .isInstanceOf(BotException.class)
                .hasMessage(expected.getMessage())
                .hasCauseInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void inlineImagesSupportBothBase64AlphabetsAndRejectMixedPayloads() {
        byte[] bytes = {(byte) 0xfb, (byte) 0xff};
        assertThat(ImageData.decodeBase64(" +/8=\n")).isEqualTo(bytes);
        assertThat(ImageData.decodeBase64("-\t_8")).isEqualTo(bytes);
        assertThatThrownBy(() -> ImageData.decodeBase64("+_8="))
                .isInstanceOfSatisfying(BotException.class,
                        e -> assertThat(e.kind()).isEqualTo(BotException.Kind.INVALID))
                .hasCauseInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void imageUrisRejectNonImagesWhileGenericUrisKeepTheirMimeType() {
        byte[] pdf = "%PDF".getBytes(UTF_8);
        byte[] webp = "RIFF1234WEBP".getBytes(UTF_8);

        assertThat(ImageData.dataUri(pdf)).isEqualTo("data:application/pdf;base64,JVBERg==");
        assertThat(ImageData.imageDataUri(pdf)).isEmpty();
        assertThat(ImageData.imageDataUri(webp)).startsWith("data:image/webp;base64,");
        assertThat(ImageData.dataUri(new byte[0])).isEmpty();
        assertThat(ImageData.imageDataUri("unknown".getBytes(UTF_8))).isEmpty();
        assertThat(ImageData.square(new byte[0], 10)).isEmpty();
    }

    @Test
    void squareCropsTheCenterAndPreservesTransparency() throws IOException {
        BufferedImage source = new BufferedImage(4, 2, BufferedImage.TYPE_INT_ARGB);
        source.setRGB(0, 0, Color.RED.getRGB());
        source.setRGB(1, 0, Color.GREEN.getRGB());
        source.setRGB(2, 0, Color.BLUE.getRGB());
        source.setRGB(3, 0, Color.RED.getRGB());

        BufferedImage result = decode(ImageData.square(png(source), 2));

        assertThat(result.getWidth()).isEqualTo(2);
        assertThat(result.getHeight()).isEqualTo(2);
        assertThat(result.getRGB(0, 0)).isEqualTo(Color.GREEN.getRGB());
        assertThat(result.getRGB(1, 0)).isEqualTo(Color.BLUE.getRGB());
        assertThat(result.getRGB(0, 1)).isZero();
    }

    @Test
    void coverKeepsAtLeastOneSourcePixelForNarrowCrops() throws IOException {
        BufferedImage source = new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB);
        source.setRGB(0, 0, Color.BLUE.getRGB());
        byte[] png = png(source);

        assertThat(decode(ImageData.cover(png, 1, 3)).getRGB(0, 1)).isEqualTo(Color.BLUE.getRGB());
        assertThat(decode(ImageData.cover(png, 3, 1)).getRGB(1, 0)).isEqualTo(Color.BLUE.getRGB());
    }

    @Test
    void fontRunsKeepJoinedEmojiAndEscapeXmlOnce() {
        assertThat(SvgText.fontSegments("中文<&👩‍💻🚀>\"", "Serif")).containsExactly(
                new SvgText.Segment("中文&lt;&amp;", "Serif", false),
                new SvgText.Segment("👩‍💻🚀", "Noto Emoji", true),
                new SvgText.Segment("&gt;&quot;", "Serif", false));
    }

    @Test
    void linesAreCenteredUsingBaselinesAndGaps() {
        List<SvgLine> lines = List.of(new SvgLine("一", 0, 20, "red"), new SvgLine("二", 24, 16, "blue"));
        assertThat(SvgText.center(lines, 100)).containsExactly(
                new SvgPositionedLine("一", 95, 20, "red"),
                new SvgPositionedLine("二", 119, 16, "blue"));
    }

    @Test
    void tablePositionsCellsAndUsesPerCellColors() {
        List<SvgColumn> columns = List.of(
                new SvgColumn("A", 100, SvgAlign.START),
                new SvgColumn("B", 100, SvgAlign.MIDDLE),
                new SvgColumn("C", 100, SvgAlign.END));
        List<SvgCell> cells = SvgTable.build(10, 20, 45, 20, columns,
                List.of(List.of("<&", "B", "C")), 14, 12, "gray", "white", List.of(List.of("", "blue")));
        assertThat(cells).hasSize(6);
        assertThat(cells.getFirst()).isEqualTo(new SvgCell("A", 10, 20, 14, "gray", "start"));
        assertThat(cells.subList(3, 6)).containsExactly(
                new SvgCell("&lt;&amp;", 10, 45, 12, "white", "start"),
                new SvgCell("B", 160, 45, 12, "blue", "middle"),
                new SvgCell("C", 310, 45, 12, "white", "end"));
    }

    private static byte[] png(BufferedImage source) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        ImageIO.write(source, "png", bytes);
        return bytes.toByteArray();
    }

    private static BufferedImage decode(String uri) throws IOException {
        String prefix = "data:image/png;base64,";
        assertThat(uri).startsWith(prefix);
        byte[] bytes = Base64.getDecoder().decode(uri.substring(prefix.length()));
        return ImageIO.read(new ByteArrayInputStream(bytes));
    }
}
