package com.zincoid.nullbot.api.cmd;

import com.zincoid.nullbot.api.exception.BotException;
import com.zincoid.nullbot.api.i18n.CmdText;
import com.zincoid.nullbot.api.model.Language;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 解析指令选项与位置参数。
 * <p>Parses command options and positional arguments.</p>
 *
 * <p>长选项名至少两个字符，不能以短横线开头。长名称优先于别名，别名为单个字母或 {@code null}。</p>
 * <p>Long names take precedence and require at least two characters without a leading dash.
 * An alias is a single letter or {@code null}.</p>
 *
 * <p>索引从 0 开始且不能为负。按索引读取不移动游标，顺序读取即使数值解析失败也会消耗参数。</p>
 * <p>Indexed reads use nonnegative, zero-based indices and preserve the cursor.
 * Sequential reads consume an argument even if numeric parsing fails.</p>
 */
public final class CmdArgs {

    private final List<String> raw;
    private final Map<String, String> options;
    private final List<String> positionals;
    private final Language language;
    private int cursor;

    private CmdArgs(
            List<String> raw, Map<String, String> options, List<String> positionals, Language language) {
        this.raw = List.copyOf(raw);
        this.options = Collections.unmodifiableMap(options);
        this.positionals = Collections.unmodifiableList(positionals);
        this.language = language == null ? Language.ZH : language;
    }

    /**
     * 解析指令参数，默认使用中文提示。
     * <p>Parses arguments with Chinese error messages.</p>
     *
     * @param params the raw argument tokens
     * @return the parsed arguments with the cursor at the start
     */
    public static CmdArgs of(List<String> params) {
        return of(params, Language.ZH);
    }

    /**
     * 无值标志按 {@code true} 处理，同名选项取最后一次的值。
     * <p>Bare flags mean {@code true}. The last value for each option name wins.</p>
     *
     * @param params   the tokens, such as {@code --name=value}, {@code -n=v} or positional text
     * @param language the language for argument errors, defaulting to Chinese
     * @return the parsed arguments with the cursor at the start
     */
    public static CmdArgs of(List<String> params, Language language) {
        if (params.isEmpty()) return new CmdArgs(List.of(), Map.of(), List.of(), language);
        Map<String, String> options = new LinkedHashMap<>();
        List<String> positionals = new ArrayList<>();
        for (String param : params) {
            if (!tryParseOption(param, options)) {
                positionals.add(param);
            }
        }
        return new CmdArgs(params, options, positionals, language);
    }

    /**
     * 按映射顺序替换原始参数中的占位符，重新解析后从头读取。
     * <p>Expands placeholders in map order and reparses the raw tokens with a fresh cursor.</p>
     *
     * @param variables the replacement text keyed by placeholder name without braces
     * @return a new argument list in the same language
     */
    public CmdArgs resolve(Map<String, String> variables) {
        return CmdArgs.of(raw.stream().map(token -> {
            for (var entry : variables.entrySet()) {
                token = token.replace("{" + entry.getKey() + "}", entry.getValue());
            }
            return token;
        }).toList(), language);
    }

    /**
     * 保留选项和原始顺序。
     * <p>Preserves the original order, including options.</p>
     *
     * @return all input tokens in an immutable list
     */
    public List<String> getRaw() {
        return raw;
    }

    /**
     * 返回全部位置参数，包含已读取的部分。
     * <p>Includes positional arguments already consumed by the cursor.</p>
     *
     * @return the read-only positional arguments
     */
    public List<String> getPos() {
        return positionals;
    }

    /**
     * 返回参数错误提示所用的语言，未指定时使用中文。
     * <p>Returns the language used for argument errors.</p>
     *
     * @return the supplied language, or {@link Language#ZH} if none was specified
     */
    public Language getLanguage() {
        return language;
    }

    /**
     * 返回下一次顺序读取的位置。
     * <p>Identifies the next positional argument.</p>
     *
     * @return the zero-based cursor, or the total size at the end
     */
    public int getCursor() {
        return cursor;
    }

    // ════ Option access ═══════════

    /**
     * 检查长名称或别名对应的选项是否存在。
     * <p>Checks for an option by long name or alias.</p>
     *
     * @param name  the long option name
     * @param alias the single-letter alias, or {@code null} if absent
     * @return true if either form is present
     * @throws BotException if the option declaration is invalid
     */
    public boolean hasOpt(String name, String alias) {
        return getOpt(name, alias, null) != null;
    }

    /**
     * 返回去掉前导短横线的选项。
     * <p>Lists parsed options without leading dashes.</p>
     *
     * @return the read-only option map in insertion order
     */
    public Map<String, String> getOpt() {
        return options;
    }

    /**
     * 读取字符串选项，长名称优先。
     * <p>Reads a string option, preferring the long name over the alias.</p>
     *
     * @param name  the long option name
     * @param alias the single-letter alias, or {@code null} if absent
     * @return the option value
     * @throws BotException if the option declaration is invalid
     * @throws CmdException if the option is absent
     */
    public String getOpt(String name, String alias) {
        String value = getOpt(name, alias, null);
        if (value == null) throw missingOpt(name, alias);
        return value;
    }

    /**
     * 读取字符串选项，长名称优先，缺失时返回默认值。
     * <p>Reads a string option by name or alias, defaulting only if absent.</p>
     *
     * @param name         the long option name
     * @param alias        the single-letter alias, or {@code null} if absent
     * @param defaultValue the fallback value if the option is absent
     * @return the option value or the default
     * @throws BotException if the option declaration is invalid
     */
    public String getOpt(String name, String alias, String defaultValue) {
        checkOption(name, alias);
        String value = options.get(name);
        if (value != null) return value;
        if (alias != null) {
            value = options.get(alias);
            if (value != null) return value;
        }
        return defaultValue;
    }

    /**
     * 读取整数选项，长名称优先。
     * <p>Reads the option as an integer, preferring the long name over the alias.</p>
     *
     * @param name  the long option name
     * @param alias the single-letter alias, or {@code null} if absent
     * @return the parsed integer
     * @throws BotException if the option declaration is invalid
     * @throws CmdException if the option is absent or malformed
     */
    public int optInt(String name, String alias) {
        return parseInt(getOpt(name, alias));
    }

    /**
     * 读取整数选项，长名称优先，仅在缺失时返回默认值。
     * <p>Reads an integer option by name or alias, defaulting only if absent.</p>
     *
     * @param name         the long option name
     * @param alias        the single-letter alias, or {@code null} if absent
     * @param defaultValue the fallback value if the option is absent
     * @return the parsed integer or the default
     * @throws BotException if the option declaration is invalid
     * @throws CmdException if the value is not a valid integer
     */
    public int optInt(String name, String alias, int defaultValue) {
        String value = getOpt(name, alias, null);
        return value == null ? defaultValue : parseInt(value);
    }

    /**
     * 读取长整数选项，长名称优先。
     * <p>Reads the option as a {@code long}, preferring the long name over the alias.</p>
     *
     * @param name  the long option name
     * @param alias the single-letter alias, or {@code null} if absent
     * @return the parsed {@code long}
     * @throws BotException if the option declaration is invalid
     * @throws CmdException if the option is absent or malformed
     */
    public long optLong(String name, String alias) {
        return parseLong(getOpt(name, alias));
    }

    /**
     * 读取长整数选项，长名称优先，仅在缺失时返回默认值。
     * <p>Reads a {@code long} option by name or alias, defaulting only if absent.</p>
     *
     * @param name         the long option name
     * @param alias        the single-letter alias, or {@code null} if absent
     * @param defaultValue the fallback value if the option is absent
     * @return the parsed {@code long} or the default
     * @throws BotException if the option declaration is invalid
     * @throws CmdException if the value is not a valid {@code long}
     */
    public long optLong(String name, String alias, long defaultValue) {
        String value = getOpt(name, alias, null);
        return value == null ? defaultValue : parseLong(value);
    }

    /**
     * 读取浮点数选项，长名称优先。
     * <p>Reads the option as a {@code double}, preferring the long name over the alias.</p>
     *
     * @param name  the long option name
     * @param alias the single-letter alias, or {@code null} if absent
     * @return the parsed {@code double}
     * @throws BotException if the option declaration is invalid
     * @throws CmdException if the option is absent or malformed
     */
    public double optDouble(String name, String alias) {
        return parseDouble(getOpt(name, alias));
    }

    /**
     * 读取浮点数选项，长名称优先，仅在缺失时返回默认值。
     * <p>Reads a {@code double} option by name or alias, defaulting only if absent.</p>
     *
     * @param name         the long option name
     * @param alias        the single-letter alias, or {@code null} if absent
     * @param defaultValue the fallback value if the option is absent
     * @return the parsed {@code double} or the default
     * @throws BotException if the option declaration is invalid
     * @throws CmdException if the value is not a valid {@code double}
     */
    public double optDouble(String name, String alias, double defaultValue) {
        String value = getOpt(name, alias, null);
        return value == null ? defaultValue : parseDouble(value);
    }

    // ════ Sequential access ═══════

    /**
     * 检查是否还可读取位置参数。
     * <p>Checks for unread positional arguments.</p>
     *
     * @return true if the next read can consume a token
     */
    public boolean hasNext() {
        return cursor < positionals.size();
    }

    /**
     * 统计全部位置参数，包含已读取的部分。
     * <p>Counts positional arguments, including those already consumed.</p>
     *
     * @return the total positional count
     */
    public int size() {
        return positionals.size();
    }

    /**
     * 检查原始输入中是否没有位置参数。
     * <p>Checks whether the input contained any positional arguments.</p>
     *
     * @return true if the total positional count is zero
     */
    public boolean isEmpty() {
        return positionals.isEmpty();
    }

    /**
     * 预览下一个位置参数，保留游标。
     * <p>Reads the next positional argument without advancing.</p>
     *
     * @return the next token
     * @throws CmdException if the cursor is at the end
     */
    public String peek() {
        return get(cursor);
    }

    /**
     * 读取并消耗下一个位置参数。
     * <p>Consumes the next positional argument.</p>
     *
     * @return the next argument
     * @throws CmdException if no arguments remain
     */
    public String next() {
        String value = get(cursor);
        cursor++;
        return value;
    }

    /**
     * 读取并消耗下一个位置参数，无剩余参数时返回默认值。
     * <p>Consumes the next positional argument or returns the default if none remain.</p>
     *
     * @param defaultValue the fallback value if no arguments remain
     * @return the next argument or the default
     */
    public String next(String defaultValue) {
        if (!hasNext()) return defaultValue;
        return positionals.get(cursor++);
    }

    /**
     * 消耗下一个位置参数并解析为整数。
     * <p>Consumes the next argument before parsing it as an integer.</p>
     *
     * @return the parsed integer
     * @throws CmdException if the argument is missing or malformed
     */
    public int nextInt() {
        return parseInt(next());
    }

    /**
     * 消耗下一个位置参数并解析为整数，仅在无剩余参数时返回默认值。
     * <p>Consumes the next argument as an integer, defaulting only if none remain.</p>
     *
     * @param defaultValue the fallback value if no arguments remain
     * @return the parsed integer or the default
     * @throws CmdException if the consumed argument is malformed
     */
    public int nextInt(int defaultValue) {
        return hasNext() ? parseInt(positionals.get(cursor++)) : defaultValue;
    }

    /**
     * 消耗下一个位置参数并解析为长整数。
     * <p>Consumes the next argument before parsing it as a {@code long}.</p>
     *
     * @return the parsed {@code long}
     * @throws CmdException if the argument is missing or malformed
     */
    public long nextLong() {
        return parseLong(next());
    }

    /**
     * 消耗下一个位置参数并解析为长整数，仅在无剩余参数时返回默认值。
     * <p>Consumes the next argument as a {@code long}, defaulting only if none remain.</p>
     *
     * @param defaultValue the fallback value if no arguments remain
     * @return the parsed {@code long} or the default
     * @throws CmdException if the consumed argument is malformed
     */
    public long nextLong(long defaultValue) {
        return hasNext() ? parseLong(positionals.get(cursor++)) : defaultValue;
    }

    /**
     * 消耗下一个位置参数并解析为浮点数。
     * <p>Consumes the next argument before parsing it as a {@code double}.</p>
     *
     * @return the parsed {@code double}
     * @throws CmdException if the argument is missing or malformed
     */
    public double nextDouble() {
        return parseDouble(next());
    }

    /**
     * 消耗下一个位置参数并解析为浮点数，仅在无剩余参数时返回默认值。
     * <p>Consumes the next argument as a {@code double}, defaulting only if none remain.</p>
     *
     * @param defaultValue the fallback value if no arguments remain
     * @return the parsed {@code double} or the default
     * @throws CmdException if the consumed argument is malformed
     */
    public double nextDouble(double defaultValue) {
        return hasNext() ? parseDouble(positionals.get(cursor++)) : defaultValue;
    }

    // ════ Remaining arguments ═════

    /**
     * 用空格连接并消耗剩余位置参数。
     * <p>Joins the remaining arguments with spaces and advances the cursor to the end.</p>
     *
     * @return the space-separated remainder
     * @throws CmdException if no arguments remain
     */
    public String rest() {
        if (cursor >= positionals.size()) throw missingArg();
        String result = String.join(" ", positionals.subList(cursor, positionals.size()));
        cursor = positionals.size();
        return result;
    }

    /**
     * 用空格连接并消耗剩余位置参数，无剩余参数时返回默认值。
     * <p>Consumes the remaining arguments or returns the default if none remain.</p>
     *
     * @param defaultValue the fallback value if no arguments remain
     * @return the space-separated remainder or the default
     */
    public String rest(String defaultValue) {
        if (cursor >= positionals.size()) return defaultValue;
        String result = String.join(" ", positionals.subList(cursor, positionals.size()));
        cursor = positionals.size();
        return result;
    }

    /**
     * 从指定索引起用空格连接位置参数，保留游标。
     * <p>Returns the space-separated text from the given index without moving the cursor.</p>
     *
     * @param index the zero-based positional index, which must be nonnegative
     * @return the space-separated suffix
     * @throws CmdException if {@code index >= size()}
     */
    public String rest(int index) {
        if (index >= positionals.size()) throw missingArg();
        return String.join(" ", positionals.subList(index, positionals.size()));
    }

    /**
     * 从指定索引起用空格连接位置参数，缺失时返回默认值，保留游标。
     * <p>Reads from the given index to the end without moving the cursor.</p>
     *
     * @param index        the zero-based positional index, which must be nonnegative
     * @param defaultValue the fallback value if {@code index >= size()}
     * @return the space-separated suffix or the default
     */
    public String rest(int index, String defaultValue) {
        if (index >= positionals.size()) return defaultValue;
        return String.join(" ", positionals.subList(index, positionals.size()));
    }

    // ════ Indexed access ══════════

    /**
     * 按索引读取位置参数，保留游标。
     * <p>Reads a positional argument by index without moving the cursor.</p>
     *
     * @param index the zero-based positional index, which must be nonnegative
     * @return the argument at the given index
     * @throws CmdException if {@code index >= size()}
     */
    public String get(int index) {
        if (index >= positionals.size()) throw missingArg();
        return positionals.get(index);
    }

    /**
     * 按索引读取位置参数，缺失时返回默认值，保留游标。
     * <p>Reads a positional argument by index without moving the cursor.</p>
     *
     * @param index        the zero-based positional index, which must be nonnegative
     * @param defaultValue the fallback value if {@code index >= size()}
     * @return the argument at the given index or the default
     */
    public String get(int index, String defaultValue) {
        return index < positionals.size() ? positionals.get(index) : defaultValue;
    }

    /**
     * 按索引读取整数，保留游标。
     * <p>Reads an integer by index without moving the cursor.</p>
     *
     * @param index the zero-based positional index, which must be nonnegative
     * @return the parsed integer
     * @throws CmdException if {@code index >= size()} or the value is malformed
     */
    public int getInt(int index) {
        return parseInt(get(index));
    }

    /**
     * 按索引读取整数，缺失时返回默认值，保留游标。
     * <p>Reads an integer by index without moving the cursor.</p>
     *
     * @param index        the zero-based positional index, which must be nonnegative
     * @param defaultValue the fallback value if {@code index >= size()}
     * @return the parsed integer or the default
     * @throws CmdException if the value is not a valid integer
     */
    public int getInt(int index, int defaultValue) {
        return index < positionals.size() ? parseInt(positionals.get(index)) : defaultValue;
    }

    /**
     * 按索引读取长整数，保留游标。
     * <p>Reads a {@code long} by index without moving the cursor.</p>
     *
     * @param index the zero-based positional index, which must be nonnegative
     * @return the parsed {@code long}
     * @throws CmdException if {@code index >= size()} or the value is malformed
     */
    public long getLong(int index) {
        return parseLong(get(index));
    }

    /**
     * 按索引读取长整数，缺失时返回默认值，保留游标。
     * <p>Reads a {@code long} by index without moving the cursor.</p>
     *
     * @param index        the zero-based positional index, which must be nonnegative
     * @param defaultValue the fallback value if {@code index >= size()}
     * @return the parsed {@code long} or the default
     * @throws CmdException if the value is not a valid {@code long}
     */
    public long getLong(int index, long defaultValue) {
        return index < positionals.size() ? parseLong(positionals.get(index)) : defaultValue;
    }

    /**
     * 按索引读取浮点数，保留游标。
     * <p>Reads a {@code double} by index without moving the cursor.</p>
     *
     * @param index the zero-based positional index, which must be nonnegative
     * @return the parsed {@code double}
     * @throws CmdException if {@code index >= size()} or the value is malformed
     */
    public double getDouble(int index) {
        return parseDouble(get(index));
    }

    /**
     * 按索引读取浮点数，缺失时返回默认值，保留游标。
     * <p>Reads a {@code double} by index without moving the cursor.</p>
     *
     * @param index        the zero-based positional index, which must be nonnegative
     * @param defaultValue the fallback value if {@code index >= size()}
     * @return the parsed {@code double} or the default
     * @throws CmdException if the value is not a valid {@code double}
     */
    public double getDouble(int index, double defaultValue) {
        return index < positionals.size() ? parseDouble(positionals.get(index)) : defaultValue;
    }

    // ════ Helpers ═════════════════

    private int parseInt(String value) {
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException e) {
            throw formatError();
        }
    }

    private long parseLong(String value) {
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException e) {
            throw formatError();
        }
    }

    private double parseDouble(String value) {
        try {
            return Double.parseDouble(value);
        } catch (NumberFormatException e) {
            throw formatError();
        }
    }

    private CmdException missingArg() {
        return CmdException.warn(CmdText.ARG_MISSING.of(language));
    }

    private CmdException formatError() {
        return CmdException.warn(CmdText.ARG_MALFORMED.of(language));
    }

    private CmdException missingOpt(String name, String alias) {
        return CmdException.warn(alias != null
                ? CmdText.ARG_MISSING_OPTION_WITH_ALIAS.of(language, name, alias)
                : CmdText.ARG_MISSING_OPTION.of(language, name));
    }

    private static void checkOption(String name, String alias) {
        if (name == null || name.length() < 2 || name.startsWith("-")) {
            throw BotException.invalid(
                    "Long option name must be at least 2 characters and not start with '-': " + name);
        }
        if (alias != null && (alias.length() != 1 || !Character.isLetter(alias.charAt(0)))) {
            throw BotException.invalid("Short option alias must be a single letter: " + alias);
        }
    }

    private static boolean tryParseOption(String token, Map<String, String> options) {
        if (token.startsWith("--")) {
            String body = token.substring(2);
            if (body.isEmpty() || body.startsWith("-")) return false;
            int separator = body.indexOf('=');
            String name = separator < 0 ? body : body.substring(0, separator);
            if (name.length() < 2) return false;
            options.put(name, separator < 0 ? "true" : body.substring(separator + 1));
            return true;
        }
        if (token.startsWith("-") && token.length() >= 2
                && Character.isLetter(token.charAt(1))) {
            String name = token.substring(1, 2);
            if (token.length() > 2 && token.charAt(2) == '=') {
                options.put(name, token.substring(3));
                return true;
            }
            if (token.length() == 2) {
                options.put(name, "true");
                return true;
            }
        }
        return false;
    }
}
