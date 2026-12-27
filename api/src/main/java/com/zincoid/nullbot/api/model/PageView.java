package com.zincoid.nullbot.api.model;

import java.util.List;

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
}
