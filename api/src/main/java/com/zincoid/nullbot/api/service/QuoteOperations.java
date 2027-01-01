package com.zincoid.nullbot.api.service;

import com.zincoid.nullbot.api.exception.BotException;
import com.zincoid.nullbot.api.model.PageView;
import com.zincoid.nullbot.api.model.QuoteInfo;

/**
 * 收录、查询与格式化语录。
 * <p>Collects, retrieves and formats quotes.</p>
 */
public interface QuoteOperations {

    // ════ Query ═══════════════════

    /**
     * 按 ID 查找语录。
     * <p>Finds a quote by id.</p>
     *
     * @param id the quote id
     * @return the quote, or null if absent
     */
    QuoteInfo find(long id);

    /**
     * 从全部语录中随机抽取一条。
     * <p>Picks a random quote from the collection.</p>
     *
     * @return a quote, or null if the collection is empty
     */
    QuoteInfo random();

    /**
     * 随机抽取指定作者的语录。
     * <p>Picks a random quote by the given author.</p>
     *
     * @param userId the author's platform id
     * @return a quote, or null if the author has none
     */
    QuoteInfo random(String userId);

    /**
     * 按正文、收录时的署名或作者 ID 搜索，按收录时间、ID 降序排列。
     * <p>Searches text, saved author name or author id and sorts by collection time then id, both descending.</p>
     *
     * @param keyword the optional search term
     * @param page    the one-based page number
     * @param size    the page size, clamped to 1..100
     * @return the page of matching quotes
     */
    PageView<QuoteInfo> page(String keyword, long page, long size);

    // ════ Records ═════════════════

    /**
     * 按原发言人的署名收录语录，保留正文空格与换行。
     * <p>Stores the speaker's attribution and the original text, including whitespace.</p>
     *
     * @param userId   the author's platform id, up to 64 UTF-16 code units
     * @param nickname the author's nickname at collection time, non-null and up to 256 UTF-16 code units
     * @param text     the nonblank quote, up to 65,535 UTF-8 bytes
     * @return the saved quote with its id and collection time
     * @throws BotException if a required value is missing or a limit is exceeded
     */
    QuoteInfo add(String userId, String nickname, String text);

    /**
     * 删除一条语录。
     * <p>Deletes a quote by id.</p>
     *
     * @param id the quote id
     * @throws BotException if the quote does not exist
     */
    void delete(Long id);

    // ════ Format ══════════════════

    /**
     * 生成带时间、编号与署名的语录文本。
     * <p>Formats a quote with its timestamp, id and attribution.</p>
     *
     * @param quote the quote to format
     * @return the formatted quote text
     */
    String format(QuoteInfo quote);

    /**
     * 判断文本是否已有语录格式的开头。
     * <p>Checks whether the text starts with a formatted quote header.</p>
     *
     * @param text the message text
     * @return true if the text has a quote header
     */
    boolean isFormatted(String text);
}
