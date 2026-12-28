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
     * <p>Finds a quote by ID.</p>
     *
     * @param id quote ID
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
     * @param userId author's platform ID
     * @return a quote, or null if the author has none
     */
    QuoteInfo random(String userId);

    /**
     * 按正文、昵称或作者 ID 搜索语录，最近收录的排在前面。
     * <p>Searches text, nickname or author ID, newest first.</p>
     *
     * @param keyword optional search term
     * @param page    one-based page number
     * @param size    page size, clamped to 1..100
     * @return matching quotes
     */
    PageView<QuoteInfo> page(String keyword, long page, long size);

    // ════ Records ═════════════════

    /**
     * 保存一条语录。
     * <p>Adds a quote to the collection.</p>
     *
     * @param userId   author's platform ID
     * @param nickname author's nickname
     * @param text     quote content
     * @return the saved quote with its ID and collection time
     * @throws BotException if the owner, nickname or quote content is missing
     */
    QuoteInfo add(String userId, String nickname, String text);

    /**
     * 删除一条语录。
     * <p>Deletes a quote by ID.</p>
     *
     * @param id quote ID
     * @throws BotException if the quote does not exist
     */
    void delete(Long id);

    // ════ Format ══════════════════

    /**
     * 生成带时间、编号与署名的语录文本。
     * <p>Formats a quote with its timestamp, ID and attribution.</p>
     *
     * @param quote the quote to format
     * @return formatted quote text
     */
    String format(QuoteInfo quote);

    /**
     * 判断文本是否已有语录格式的开头。
     * <p>Checks whether the text starts with a formatted quote header.</p>
     *
     * @param text message text
     * @return true if the text has a quote header
     */
    boolean isFormatted(String text);
}
