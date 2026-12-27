package com.zincoid.nullbot.core.module.common;

import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.zincoid.nullbot.api.exception.BotException;
import com.zincoid.nullbot.api.model.PageView;
import com.zincoid.nullbot.api.model.QuoteInfo;
import com.zincoid.nullbot.core.platform.persistence.PageUtils;
import com.zincoid.nullbot.core.platform.persistence.mapper.QuoteMapper;
import com.zincoid.nullbot.core.platform.persistence.po.Quote;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Pattern;

/**
 * {@link QuoteService} 的默认实现。
 * <p>Default implementation of {@link QuoteService}.</p>
 */
@Slf4j
@Service
public class QuoteServiceImpl extends ServiceImpl<QuoteMapper, Quote> implements QuoteService {

    private static final DateTimeFormatter FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    private static final Pattern FORMATTED_PATTERN = Pattern.compile(
            "^\\[\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}]\\[No\\.\\d+][\\s\\S]*");

    // ════ Query ═══════════════════

    @Override
    public QuoteInfo find(long id) {
        return info(getById(id));
    }

    @Override
    public QuoteInfo random() {
        return pick(null);
    }

    @Override
    public QuoteInfo random(String userId) {
        if (userId == null || userId.isBlank()) throw BotException.invalid("Missing key: userId");
        return pick(userId);
    }

    @Override
    public PageView<QuoteInfo> page(String keyword, long page, long size) {
        String key = keyword == null || keyword.isBlank() ? null : keyword.trim();
        var result = lambdaQuery()
                .and(key != null, q -> q.like(Quote::getText, key)
                        .or().like(Quote::getNickname, key)
                        .or().like(Quote::getUserId, key))
                .orderByDesc(Quote::getTime)
                .orderByDesc(Quote::getId)
                .page(PageUtils.of(page, size));
        return PageUtils.view(result, QuoteServiceImpl::info);
    }

    // ════ Records ═════════════════

    @Override
    public QuoteInfo add(String userId, String nickname, String text) {
        if (userId == null || userId.isBlank()) throw BotException.invalid("Missing key: userId");
        if (nickname == null) throw BotException.invalid("Missing key: nickname");
        if (text == null || text.isBlank()) throw BotException.invalid("Missing key: text");
        Quote quote = Quote.builder()
                .time(LocalDateTime.now())
                .userId(userId)
                .nickname(nickname)
                .text(text)
                .build();
        save(quote);
        log.info("Quote added: {}", quote.getId());
        return info(quote);
    }

    @Override
    public void delete(Long id) {
        if (id == null) throw BotException.invalid("Missing key: id");
        if (!removeById(id)) throw BotException.notFound("Quote not found: " + id);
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
        long count = lambdaQuery().eq(userId != null, Quote::getUserId, userId).count();
        if (count == 0) return null;
        long offset = ThreadLocalRandom.current().nextLong(count);
        Quote quote = lambdaQuery()
                .eq(userId != null, Quote::getUserId, userId)
                .last("LIMIT 1 OFFSET " + offset)
                .one();
        return info(quote);
    }

    private static QuoteInfo info(Quote quote) {
        if (quote == null) return null;
        return new QuoteInfo(quote.getId(), quote.getTime(), quote.getUserId(),
                quote.getNickname(), quote.getText());
    }
}
