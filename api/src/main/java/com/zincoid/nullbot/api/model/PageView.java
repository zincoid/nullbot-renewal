package com.zincoid.nullbot.api.model;

import java.util.List;
import java.util.function.Function;

/**
 * 分页查询的只读结果。
 * <p>Read-only page of query results.</p>
 *
 * @param items the page items
 * @param total the total item count
 * @param page  the current page number
 * @param size  the page size
 * @param <T>   the item type
 */
public record PageView<T>(List<T> items, long total, long page, long size) {

    public PageView {
        items = List.copyOf(items);
    }

    /**
     * 转换当前页的条目，保留总数与分页参数。
     * <p>Maps the items while retaining the count and pagination parameters.</p>
     *
     * @param mapper the function that converts each item
     * @param <R>    the result item type
     * @return a page of converted items
     */
    public <R> PageView<R> map(Function<? super T, R> mapper) {
        return new PageView<>(items.stream().map(mapper).toList(), total, page, size);
    }
}
