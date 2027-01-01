package com.zincoid.nullbot.api.cmd;

import com.zincoid.nullbot.api.exception.BotException;
import com.zincoid.nullbot.api.i18n.CmdText;
import com.zincoid.nullbot.api.input.InputMode;
import com.zincoid.nullbot.api.input.InputResult;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * 按页展示条目，发起人可翻页、按整个列表的序号选择条目或结束。
 * <p>Displays pages and accepts selections by item number across the full list.</p>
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
     * 创建分页构建器，默认从末页开始。
     * <p>Creates a pager builder that starts on the last page by default.</p>
     *
     * @param title    the page title
     * @param values   the nonempty list of items in display order
     * @param renderer the function that formats each item without its number
     * @param <T>      the item type
     * @return a new builder
     */
    public static <T> Builder<T> builder(
            String title, List<T> values, Function<? super T, String> renderer) {
        return new Builder<>(title, values, renderer);
    }

    /**
     * 显示当前页，等待发起人翻页、选择条目或结束。超时或取消时退出。
     * <p>Waits in the original chat for {@code Up}, {@code Down}, {@code End} or an item number.
     * The session ends on timeout or cancellation.</p>
     *
     * @param ctx the command context identifying the chat and caller
     * @throws BotException if the input wait conflicts with another, fails or is interrupted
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
     * 配置分页显示和选择行为。校验在 {@link #build()} 时执行。
     * <p>Configures pagination and selection. {@link #build()} validates the settings.</p>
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
         * 选中有效条目时执行回调。序号从 1 开始，跨页连续编号。
         * <p>Invokes the callback for a valid one-based selection across all pages.</p>
         *
         * @param action the callback for the selected item, or {@code null} to clear it
         * @return this builder
         */
        public Builder<T> action(Consumer<? super T> action) {
            this.action = action;
            return this;
        }

        /**
         * 设置每页条数，默认 10 项。
         * <p>Sets the page size, defaulting to 10 items.</p>
         *
         * @param size the number of items per page, which must be positive
         * @return this builder
         */
        public Builder<T> size(int size) {
            this.size = size;
            return this;
        }

        /**
         * 设置初始页，默认从末页开始。超出范围的页码取最近的有效页。
         * <p>Clamps the starting page to the valid range. Defaults to the last page.</p>
         *
         * @param initialPage the one-based page number
         * @return this builder
         */
        public Builder<T> initialPage(int initialPage) {
            this.initialPage = initialPage;
            return this;
        }

        /**
         * 设置每次等待输入的超时时间，默认 30 秒。
         * <p>Sets the timeout for each reply, defaulting to 30 seconds.</p>
         *
         * @param timeout the timeout in seconds, which must be positive
         * @return this builder
         */
        public Builder<T> timeout(long timeout) {
            this.timeout = timeout;
            return this;
        }

        /**
         * 设置是否允许连续选择，默认选中一个有效条目后结束。
         * <p>Controls whether input continues after a valid selection. The default is to stop.</p>
         *
         * @param continuous whether to keep accepting input after each selection
         * @return this builder
         */
        public Builder<T> continuous(boolean continuous) {
            this.continuous = continuous;
            return this;
        }

        /**
         * 允许同一用户在本会话中的后续个人等待替换当前等待，默认关闭。
         * <p>Allows a later {@link InputMode#PS} wait to replace this one. Off by default.</p>
         *
         * @param replaceable whether a later wait for this user in the same chat may replace this one
         * @return this builder
         */
        public Builder<T> coverable(boolean replaceable) {
            this.replaceable = replaceable;
            return this;
        }

        /**
         * 校验参数并创建分页器。
         * <p>Validates the settings and builds the pager.</p>
         *
         * @return a new pager positioned at the initial page
         * @throws BotException if the title, list or renderer is null, the list is empty,
         *         or the page size or timeout is not positive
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
