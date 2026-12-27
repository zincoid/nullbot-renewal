package com.zincoid.nullbot.plugin.symmetry.service;

import com.zincoid.nullbot.core.module.http.HttpService;
import com.zincoid.nullbot.core.platform.exception.BotException;
import com.zincoid.nullbot.spi.model.MsgContent;
import lombok.RequiredArgsConstructor;

import java.awt.Graphics2D;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Base64;
import javax.imageio.ImageIO;

/**
 * 读取来源图片并按指定方向生成对称 PNG。
 * <p>Loads source images and renders symmetric PNGs in the requested direction.</p>
 */
@RequiredArgsConstructor
public final class SymmetryService {

    private static final HttpService.Options OPTIONS = HttpService.Options.defaults()
            .withConnectTimeout(Duration.ofSeconds(10))
            .withRequestTimeout(Duration.ofSeconds(20))
            .withMaxBytes(32 * 1024 * 1024)
            .withHeader("User-Agent", "NullBot-Symmetry/1.0");

    private final HttpService http;

    // ════ Render ══════════════════

    /**
     * 从内联数据、URL 或本地路径读取图片，保留指定的一半并镜像到另一侧。
     * <p>Reads an inline image, URL, or local path and mirrors the selected half.</p>
     *
     * @param source the image source
     * @param mode   the side to keep
     * @return the encoded PNG bytes
     * @throws SymmetryException if reading, decoding, or encoding fails
     */
    public byte[] render(String source, Mode mode) {
        BufferedImage sourceImage = decode(fetch(source));
        BufferedImage result = symmetry(sourceImage, mode);
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            if (!ImageIO.write(result, "png", out))
                throw new SymmetryException("No PNG writer");
            return out.toByteArray();
        } catch (IOException e) {
            throw new SymmetryException("PNG encoding failed", e);
        }
    }

    // ════ Helpers ═════════════════

    private byte[] fetch(String source) {
        try {
            if (source.startsWith(MsgContent.BASE64_PREFIX))
                return decodeBase64(source.substring(MsgContent.BASE64_PREFIX.length()));
            if (source.startsWith("data:")) {
                int comma = source.indexOf(',');
                if (comma < 0) throw new SymmetryException("Malformed data URI");
                return decodeBase64(source.substring(comma + 1));
            }
            if (source.startsWith("http://") || source.startsWith("https://")) {
                HttpService.Response response = http.get(source, OPTIONS);
                if (response.status() != 200)
                    throw new SymmetryException("HTTP " + response.status());
                return response.body();
            }
            if (source.startsWith("file:"))
                return Files.readAllBytes(Path.of(URI.create(source)));
            return Files.readAllBytes(Path.of(source));
        } catch (IOException | BotException e) {
            throw new SymmetryException("Image download failed", e);
        } catch (SymmetryException e) {
            throw e;
        } catch (RuntimeException e) {
            throw new SymmetryException("Malformed image source", e);
        }
    }

    private static BufferedImage decode(byte[] bytes) {
        try (ByteArrayInputStream in = new ByteArrayInputStream(bytes)) {
            BufferedImage image = ImageIO.read(in);
            if (image == null) throw new SymmetryException("Unsupported image format");
            return image;
        } catch (IOException e) {
            throw new SymmetryException("Image decoding failed", e);
        }
    }

    private static byte[] decodeBase64(String value) {
        String payload = value.replaceAll("\\s+", "");
        try {
            return Base64.getDecoder().decode(payload);
        } catch (IllegalArgumentException e) {
            return Base64.getUrlDecoder().decode(payload);
        }
    }

    // 奇数宽高的中线始终取自原图，镜像部分从中线之外开始。
    private static BufferedImage symmetry(BufferedImage source, Mode mode) {
        int width = source.getWidth();
        int height = source.getHeight();
        BufferedImage result = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = result.createGraphics();
        try {
            switch (mode) {
                case LEFT -> {
                    int half = (width + 1) / 2;
                    graphics.setClip(half, 0, width - half, height);
                    graphics.drawImage(source, flipX(width), null);
                    graphics.setClip(null);
                    graphics.drawImage(source, 0, 0, half, height, 0, 0, half, height, null);
                }
                case RIGHT -> {
                    int start = width / 2;
                    graphics.setClip(0, 0, start, height);
                    graphics.drawImage(source, flipX(width), null);
                    graphics.setClip(null);
                    graphics.drawImage(source, start, 0, width, height, start, 0, width, height, null);
                }
                case TOP -> {
                    int half = (height + 1) / 2;
                    graphics.setClip(0, half, width, height - half);
                    graphics.drawImage(source, flipY(height), null);
                    graphics.setClip(null);
                    graphics.drawImage(source, 0, 0, width, half, 0, 0, width, half, null);
                }
                case BOTTOM -> {
                    int start = height / 2;
                    graphics.setClip(0, 0, width, start);
                    graphics.drawImage(source, flipY(height), null);
                    graphics.setClip(null);
                    graphics.drawImage(source, 0, start, width, height, 0, start, width, height, null);
                }
            }
        } finally {
            graphics.dispose();
        }
        return result;
    }

    private static AffineTransform flipX(int width) {
        return new AffineTransform(-1, 0, 0, 1, width, 0);
    }

    private static AffineTransform flipY(int height) {
        return new AffineTransform(1, 0, 0, -1, 0, height);
    }

    // ════ Models ══════════════════

    /**
     * 原图中保留不变的一侧。
     * <p>The side of the original image to preserve.</p>
     */
    public enum Mode {
        LEFT, RIGHT, TOP, BOTTOM
    }
}
