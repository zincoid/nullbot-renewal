package com.zincoid.nullbot.core.module.common;

import com.baomidou.mybatisplus.spring.service.IService;
import com.zincoid.nullbot.api.service.QuoteOperations;
import com.zincoid.nullbot.core.platform.persistence.po.Quote;

/**
 * 语录的业务操作与持久化服务。
 * <p>Host service for quote operations and persistence.</p>
 */
public interface QuoteService extends QuoteOperations, IService<Quote> {
}
