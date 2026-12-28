package com.zincoid.nullbot.plugin.say.render;

import com.zincoid.nullbot.api.model.QuoteInfo;
import com.zincoid.nullbot.api.render.PluginRenderer;
import com.zincoid.nullbot.api.render.layout.SvgText;

import java.text.BreakIterator;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 语录卡片排版：换行、截断、emoji 分段与转义。
 * <p>Quote card layout: wrapping, truncation, emoji runs, and escaping.</p>
 */
public final class QuoteCard {

    private static final int MAX_UNITS = 40;
    private static final int MAX_LINES = 7;
    private static final String TEXT_FAMILY = "Noto Serif CJK SC";

    private QuoteCard() {
    }

    /**
     * 渲染语录卡片。
     * <p>Renders the quote card.</p>
     *
     * @param renderer the plugin renderer
     * @param quote    the quote to draw
     * @param avatar   the avatar data URI, or blank
     * @return the PNG bytes
     */
    public static byte[] render(PluginRenderer renderer, QuoteInfo quote, String avatar) {
        String text = quote.text().strip();
        if (!text.startsWith("“")) {
            text = "“" + text;
        }
        if (!text.endsWith("”")) {
            text += "”";
        }
        List<String> lines = wrap(text);
        if (lines.size() > MAX_LINES) {
            lines = new ArrayList<>(lines.subList(0, MAX_LINES));
            int last = lines.size() - 1;
            lines.set(last, truncated(lines.get(last)));
        }
        String author = quote.nickname() == null ? "" : quote.nickname();
        if (quote.id() != null) {
            author += " (" + quote.userId() + ")";
        }
        return renderer.template("say.jte", Map.of(
                "avatar", avatar,
                "lines", lines.stream().map(line -> SvgText.fontSegments(line, TEXT_FAMILY)).toList(),
                "author", SvgText.escape(author)
        ));
    }

    private static List<String> wrap(String text) {
        List<String> lines = new ArrayList<>();
        for (String paragraph : text.strip().split("\\R")) {
            String value = paragraph.strip();
            if (value.isEmpty()) {
                if (!lines.isEmpty()) {
                    lines.add("");
                }
                continue;
            }
            BreakIterator iterator = BreakIterator.getLineInstance(Locale.ROOT);
            iterator.setText(value);
            StringBuilder line = new StringBuilder();
            int units = 0;
            int start = iterator.first();
            for (int end = iterator.next(); end != BreakIterator.DONE; start = end, end = iterator.next()) {
                String chunk = value.substring(start, end);
                int width = units(chunk);
                if (units + width > MAX_UNITS && !line.isEmpty()) {
                    lines.add(line.toString().stripTrailing());
                    line.setLength(0);
                    units = 0;
                }
                line.append(chunk);
                units += width;
            }
            if (!line.isEmpty()) {
                lines.add(line.toString().stripTrailing());
            }
        }
        if (lines.isEmpty()) {
            lines.add("");
        }
        return lines;
    }

    private static String truncated(String line) {
        String suffix = "…”";
        if (line.endsWith("”")) {
            line = line.substring(0, line.length() - 1);
        }
        while (!line.isEmpty() && units(line) + units(suffix) > MAX_UNITS) {
            line = line.substring(0, line.offsetByCodePoints(line.length(), -1));
        }
        return line + suffix;
    }

    private static int units(String value) {
        return value.codePoints().map(codePoint -> wide(codePoint) ? 2 : 1).sum();
    }

    private static boolean wide(int codePoint) {
        return Character.isIdeographic(codePoint)
                || (codePoint >= 0x2010 && codePoint <= 0x205E)
                || codePoint >= 0x2E00;
    }
}
