package com.zincoid.nullbot.core.module.content;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.zincoid.nullbot.api.exception.BotException;
import com.zincoid.nullbot.api.model.PageView;
import com.zincoid.nullbot.api.model.QuoteInfo;
import com.zincoid.nullbot.api.service.QuoteOperations;
import com.zincoid.nullbot.core.module.identity.IdentityValidation;
import com.zincoid.nullbot.core.platform.persistence.PageUtils;
import com.zincoid.nullbot.core.platform.persistence.mapper.QuoteMapper;
import com.zincoid.nullbot.core.platform.persistence.po.Quote;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Pattern;

/**
 * 管理语录、随机抽取和展示格式。
 * <p>Stores, samples and formats quotes.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class QuoteService implements QuoteOperations {

    private static final int MAX_TEXT_BYTES = 65_535;
    private static final DateTimeFormatter FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    private static final Pattern FORMATTED_PATTERN = Pattern.compile(
            "^\\[\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}]\\[No\\.\\d+][\\s\\S]*");

    private final QuoteMapper quoteMapper;

    // ════ Query ═══════════════════

    @Override
    public QuoteInfo find(long id) {
        return info(quoteMapper.selectById(id));
    }

    @Override
    public QuoteInfo random() {
        return pick(null);
    }

    @Override
    public QuoteInfo random(String userId) {
        IdentityValidation.checkId(userId, "userId");
        return pick(userId);
    }

    @Override
    public PageView<QuoteInfo> page(String keyword, long page, long size) {
        String key = keyword == null || keyword.isBlank() ? null : keyword.trim();
        LambdaQueryWrapper<Quote> query = Wrappers.lambdaQuery(Quote.class)
                .and(key != null, q -> q.like(Quote::getText, key)
                        .or().like(Quote::getAuthorName, key)
                        .or().like(Quote::getAuthorId, key))
                .orderByDesc(Quote::getCreatedAt)
                .orderByDesc(Quote::getId);
        Page<Quote> result = quoteMapper.selectPage(PageUtils.of(page, size), query);
        return PageUtils.view(result, QuoteService::info);
    }

    // ════ Records ═════════════════

    @Override
    public QuoteInfo add(String userId, String nickname, String text) {
        IdentityValidation.checkId(userId, "userId");
        if (nickname == null) throw BotException.invalid("Missing key: nickname");
        if (nickname.length() > 256) throw BotException.invalid("nickname must not exceed 256 characters");
        if (text == null || text.isBlank()) throw BotException.invalid("Missing key: text");
        // Use the MySQL TEXT byte limit in both databases to prevent truncation
        if (text.getBytes(StandardCharsets.UTF_8).length > MAX_TEXT_BYTES) {
            throw BotException.invalid("Quote text must not exceed " + MAX_TEXT_BYTES + " UTF-8 bytes");
        }
        Quote quote = Quote.builder()
                .authorId(userId)
                .authorName(nickname)
                .text(text)
                .createdAt(LocalDateTime.now().truncatedTo(ChronoUnit.MILLIS))
                .build();
        quoteMapper.insert(quote);
        log.info("Quote added: {}", quote.getId());
        return info(quote);
    }

    @Override
    public void delete(Long id) {
        if (id == null) throw BotException.invalid("Missing key: id");
        if (quoteMapper.deleteById(id) == 0) throw BotException.notFound("Quote not found: " + id);
        log.info("Quote deleted: {}", id);
    }

    // ════ Format ══════════════════

    @Override
    public String format(QuoteInfo quote) {
        String time = quote.time() == null ? "" : quote.time().format(FORMATTER);
        return """
                [%s][No.%d]
                %s
                \t—— %s(%s)""".formatted(
                time, quote.id(), quote.text(), quote.nickname(), quote.userId());
    }

    @Override
    public boolean isFormatted(String text) {
        return FORMATTED_PATTERN.matcher(text).matches();
    }

    private QuoteInfo pick(String userId) {
        LambdaQueryWrapper<Quote> query = Wrappers.lambdaQuery(Quote.class)
                .eq(userId != null, Quote::getAuthorId, userId);
        long count = quoteMapper.selectCount(query);
        if (count == 0) return null;
        long offset = ThreadLocalRandom.current().nextLong(count);
        return info(quoteMapper.selectOne(query.last("LIMIT 1 OFFSET " + offset)));
    }

    private static QuoteInfo info(Quote quote) {
        if (quote == null) return null;
        return new QuoteInfo(quote.getId(), quote.getCreatedAt(), quote.getAuthorId(),
                quote.getAuthorName(), quote.getText());
    }
}
