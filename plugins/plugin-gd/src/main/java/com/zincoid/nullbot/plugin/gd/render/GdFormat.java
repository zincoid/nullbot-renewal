package com.zincoid.nullbot.plugin.gd.render;

import com.zincoid.nullbot.api.model.Language;
import com.zincoid.nullbot.plugin.gd.model.B20View;
import com.zincoid.nullbot.plugin.gd.model.LevelView;

import java.util.Locale;

/**
 * GD 图片和文本共用的数值、描述与排行文案格式。
 * <p>Formats numbers, descriptions and ranking labels for GD cards and text.</p>
 */
final class GdFormat {

    private GdFormat() {
    }

    static String b20Label(B20View view, Language language) {
        return (view.local() ? GdText.LOCAL_B20 : GdText.GDDL_B20).of(language);
    }

    static String b20Note(B20View view, Language language) {
        return (view.local() ? GdText.LOCAL_B20_NOTE : GdText.GDDL_B20_NOTE).of(language);
    }

    static String number(int value) {
        return String.format(Locale.ROOT, "%,d", value);
    }

    static String objectCount(int value) {
        return number(value) + (value == LevelView.OBJECT_COUNT_CAP ? "+" : "");
    }

    static String decimal(Double value) {
        return value == null || value.isNaN() ? "-" : score(value);
    }

    static String score(double value) {
        return String.format(Locale.ROOT, "%.2f", value);
    }

    static String description(String value, int max) {
        if (value == null) return "";
        return truncate(value.replaceAll("\\s+", " ").strip(), max);
    }

    static String truncate(String value, int max) {
        if (value == null) return "";
        if (value.codePointCount(0, value.length()) <= max) return value;
        return value.substring(0, value.offsetByCodePoints(0, max)) + "…";
    }
}
