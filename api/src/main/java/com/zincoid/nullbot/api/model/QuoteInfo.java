package com.zincoid.nullbot.api.model;

import java.time.LocalDateTime;

/**
 * 语录内容、作者与收录时间。
 * <p>A quote with its author and collection time.</p>
 *
 * @param id       the quote ID
 * @param time     time of collection
 * @param userId   the author platform user ID
 * @param nickname the author nickname at collection time
 * @param text     the quote content
 */
public record QuoteInfo(Long id, LocalDateTime time, String userId, String nickname, String text) {
}
