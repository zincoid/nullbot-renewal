package com.zincoid.nullbot.api.cmd;

import com.zincoid.nullbot.api.exception.BotException;
import com.zincoid.nullbot.api.i18n.CmdText;
import com.zincoid.nullbot.api.input.InputMode;
import com.zincoid.nullbot.api.input.InputResult;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * 指令分页器：发送分页内容并等待用户输入翻页、选择或结束。
 * <p>Command pager: sends pages and waits for user input to navigate, select, or end.</p>
 *
 * @param <T> the item type
 */
public final class CmdPager<T> {

    private static final String INPUT_PATTERN = "[1-9]\\d*|(?i:up|down|end)";
    private static final long DEFAULT_TIMEOUT = 30;
    private static final int DEFAULT_SIZE = 10;

    private final String title;
    private final List<T> values;
    private final Function<? super T, String> renderer;
    private final Consumer<? super T> action;
    private final int total;
    private final int size;
    private final int pages;
    private final long timeout;
    private final boolean continuous;
    private final boolean replaceable;

    private int current;

    private CmdPager(Builder<T> builder, int total, int pages, int current) {
        this.title = builder.title;
        this.values = builder.values;
        this.renderer = builder.renderer;
        this.action = builder.action;
        this.total = total;
        this.size = builder.size;
        this.pages = pages;
        this.timeout = builder.timeout;
        this.continuous = builder.continuous;
        this.replaceable = builder.replaceable;
        this.current = current;
    }

    /**
     * 创建指令分页器构建器。
     * <p>Creates a command pager builder.</p>
     *
     * @param title    the page title
     * @param values   the values to page through
     * @param renderer the list item renderer
     * @param <T>      the item type
     * @return the builder
     */
    public static <T> Builder<T> builder(
            String title, List<T> values, Function<? super T, String> renderer) {
        return new Builder<>(title, values, renderer);
    }

    /**
     * 在当前会话中显示初始页并等待用户操作，直到结束或超时。
     * <p>Shows the initial page and waits for user actions until the session ends or times out.</p>
     *
     * @param ctx the command context
     */
    public void start(CmdContext ctx) {
        if (!replaceable && ctx.isInputting(InputMode.PS)) {
            throw BotException.conflict("Input wait already active: " + ctx.event().userId());
        }
        sendPage(ctx);
        while (true) {
            List<InputResult> inputs = ctx.input(InputMode.PS, INPUT_PATTERN, timeout, replaceable);
            if (inputs.isEmpty()) {
                ctx.send(CmdText.PAGE_TIMEOUT);
                return;
            }
            String input = inputs.getFirst().message().trim();
            if (input.equalsIgnoreCase("end")) {
                ctx.send(CmdText.PAGE_END);
                return;
            }
            if (input.equalsIgnoreCase("up")) {
                if (current > 1) {
                    current--;
                    sendPage(ctx);
                } else {
                    ctx.send(CmdText.PAGE_TOP);
                }
                continue;
            }
            if (input.equalsIgnoreCase("down")) {
                if (current < pages) {
                    current++;
                    sendPage(ctx);
                } else {
                    ctx.send(CmdText.PAGE_BOTTOM);
                }
                continue;
            }
            int index;
            try {
                index = Integer.parseInt(input);
            } catch (NumberFormatException e) {
                ctx.send(CmdText.PAGE_INVALID, input);
                continue;
            }
            if (index > total) {
                ctx.send(CmdText.PAGE_INVALID, input);
                continue;
            }
            if (action != null) {
                action.accept(values.get(index - 1));
            }
            if (!continuous) {
                ctx.send(CmdText.PAGE_END);
                return;
            }
        }
    }

    private void sendPage(CmdContext ctx) {
        int from = (current - 1) * size;
        int to = Math.min(from + size, total);
        StringBuilder body = new StringBuilder();
        for (int i = from; i < to; i++) {
            if (i > from) {
                body.append('\n');
            }
            body.append(i + 1).append(". ").append(renderer.apply(values.get(i)));
        }
        ctx.send(ctx.text(CmdText.PAGE_HEADER, title, total)
                + "\n" + body
                + "\n\n" + ctx.text(CmdText.PAGE_FOOTER, current, pages, size));
    }

    /**
     * 指令分页器构建器。
     * <p>Builder of a command pager.</p>
     *
     * @param <T> the item type
     */
    public static final class Builder<T> {

        private final String title;
        private final List<T> values;
        private final Function<? super T, String> renderer;

        private Consumer<? super T> action;
        private int size = DEFAULT_SIZE;
        private int initialPage = Integer.MAX_VALUE;
        private long timeout = DEFAULT_TIMEOUT;
        private boolean continuous;
        private boolean replaceable;

        private Builder(String title, List<T> values, Function<? super T, String> renderer) {
            this.title = title;
            this.values = values;
            this.renderer = renderer;
        }

        /**
         * 选择有效条目后执行回调。
         * <p>Runs a callback when the user selects a valid item.</p>
         *
         * @param action callback receiving the selected item
         * @return this builder
         */
        public Builder<T> action(Consumer<? super T> action) {
            this.action = action;
            return this;
        }

        /**
         * 设置每页条数，默认为 10。
         * <p>Sets the number of items per page, defaulting to 10.</p>
         *
         * @param size positive page size
         * @return this builder
         */
        public Builder<T> size(int size) {
            this.size = size;
            return this;
        }

        /**
         * 设置初始页，默认从末页开始。
         * <p>Sets the first page to show, defaulting to the last page.</p>
         *
         * @param initialPage one-based page number clamped to the available range
         * @return this builder
         */
        public Builder<T> initialPage(int initialPage) {
            this.initialPage = initialPage;
            return this;
        }

        /**
         * 设置每次等待输入的超时时间，默认为 30 秒。
         * <p>Sets the per-reply timeout, defaulting to 30 seconds.</p>
         *
         * @param timeout positive timeout in seconds
         * @return this builder
         */
        public Builder<T> timeout(long timeout) {
            this.timeout = timeout;
            return this;
        }

        /**
         * 指定选中条目后是否继续等待操作。
         * <p>Controls whether a selection ends the session.</p>
         *
         * @param continuous true to keep accepting input after selection
         * @return this builder
         */
        public Builder<T> continuous(boolean continuous) {
            this.continuous = continuous;
            return this;
        }

        /**
         * 允许后续等待替换当前分页会话。
         * <p>Controls whether a later wait may replace the active pager.</p>
         *
         * @param replaceable true to allow replacement
         * @return this builder
         */
        public Builder<T> coverable(boolean replaceable) {
            this.replaceable = replaceable;
            return this;
        }

        /**
         * 构建指令分页器。
         * <p>Builds the command pager.</p>
         *
         * @return the command pager
         */
        public CmdPager<T> build() {
            if (title == null) throw BotException.invalid("Missing key: title");
            if (values == null || values.isEmpty()) throw BotException.invalid("Missing key: values");
            if (renderer == null) throw BotException.invalid("Missing key: renderer");
            if (size <= 0) throw BotException.invalid("Malformed size: " + size);
            if (timeout <= 0) throw BotException.invalid("Malformed timeout: " + timeout);
            int total = values.size();
            int pages = (total + size - 1) / size;
            int current = Math.clamp(initialPage, 1, pages);
            return new CmdPager<>(this, total, pages, current);
        }
    }
}
