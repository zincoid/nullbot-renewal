package com.zincoid.nullbot.core.bot.cmd;

import com.zincoid.nullbot.core.bot.input.InputMode;
import com.zincoid.nullbot.core.bot.input.InputResult;
import com.zincoid.nullbot.core.module.i18n.Text;
import com.zincoid.nullbot.core.platform.exception.BotException;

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
    private final boolean coverable;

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
        this.coverable = builder.coverable;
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
    public static <T> Builder<T> builder(String title, List<T> values,
                                         Function<? super T, String> renderer) {
        return new Builder<>(title, values, renderer);
    }

    /**
     * 在当前会话中显示初始页并等待用户操作，直到结束或超时。
     * <p>Shows the initial page and waits for user actions until the session ends or times out.</p>
     *
     * @param ctx the command context
     */
    public void start(CmdContext ctx) {
        if (!coverable && ctx.isInputting(InputMode.PS))
            throw BotException.conflict("Input wait already active: " + ctx.event().userId());
        sendPage(ctx);
        while (true) {
            List<InputResult> inputs = ctx.input(InputMode.PS, INPUT_PATTERN, timeout, coverable);
            if (inputs.isEmpty()) {
                ctx.send(Text.PAGE_TIMEOUT);
                return;
            }
            String input = inputs.getFirst().message().trim();
            if (input.equalsIgnoreCase("end")) {
                ctx.send(Text.PAGE_END);
                return;
            }
            if (input.equalsIgnoreCase("up")) {
                if (current > 1) {
                    current--;
                    sendPage(ctx);
                } else {
                    ctx.send(Text.PAGE_TOP);
                }
                continue;
            }
            if (input.equalsIgnoreCase("down")) {
                if (current < pages) {
                    current++;
                    sendPage(ctx);
                } else {
                    ctx.send(Text.PAGE_BOTTOM);
                }
                continue;
            }
            int index;
            try {
                index = Integer.parseInt(input);
            } catch (NumberFormatException e) {
                ctx.send(Text.PAGE_INVALID, input);
                continue;
            }
            if (index > total) {
                ctx.send(Text.PAGE_INVALID, input);
                continue;
            }
            if (action != null) action.accept(values.get(index - 1));
            if (!continuous) {
                ctx.send(Text.PAGE_END);
                return;
            }
        }
    }

    // ════ Helpers ═════════════════

    private void sendPage(CmdContext ctx) {
        int from = (current - 1) * size;
        int to = Math.min(from + size, total);
        StringBuilder body = new StringBuilder();
        for (int i = from; i < to; i++) {
            if (i > from) body.append('\n');
            body.append(i + 1).append(". ").append(renderer.apply(values.get(i)));
        }
        ctx.send(ctx.text(Text.PAGE_HEADER, title, total)
                + "\n" + body
                + "\n\n" + ctx.text(Text.PAGE_FOOTER, current, pages, size));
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
        private boolean coverable;

        private Builder(String title, List<T> values, Function<? super T, String> renderer) {
            this.title = title;
            this.values = values;
            this.renderer = renderer;
        }

        public Builder<T> action(Consumer<? super T> action) {
            this.action = action;
            return this;
        }

        public Builder<T> size(int size) {
            this.size = size;
            return this;
        }

        public Builder<T> initialPage(int initialPage) {
            this.initialPage = initialPage;
            return this;
        }

        public Builder<T> timeout(long timeout) {
            this.timeout = timeout;
            return this;
        }

        public Builder<T> continuous(boolean continuous) {
            this.continuous = continuous;
            return this;
        }

        public Builder<T> coverable(boolean coverable) {
            this.coverable = coverable;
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
