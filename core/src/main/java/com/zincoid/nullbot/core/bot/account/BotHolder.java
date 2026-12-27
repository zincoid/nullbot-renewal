package com.zincoid.nullbot.core.bot.account;

import com.zincoid.nullbot.core.platform.exception.BotException;
import com.zincoid.nullbot.spi.port.BotClient;
import com.zincoid.nullbot.spi.port.BotLifecycle;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * 机器人账号持有器，维护当前在线的唯一账号及其出站端口。
 * <p>Bot account holder: holds the single online account and its outbound port.</p>
 */
@Slf4j
@Component
public class BotHolder implements BotLifecycle {

    private Session session;

    // ════ Lifecycle ═══════════════

    /**
     * 记录账号上线；已有在线账号时拒绝新的账号。
     * <p>Logs an account coming online and rejects another account while one is online.</p>
     *
     * @param selfId the bot account id
     * @param client the outbound port for this account
     */
    @Override
    public synchronized void online(String selfId, BotClient client) {
        if (session != null)
            throw BotException.conflict("Bot already online: " + session.selfId());
        session = new Session(selfId, client);
        log.info("Bot online: {}", selfId);
    }

    /**
     * 记录账号下线并清空在线账号。
     * <p>Logs an account going offline and clears the online account.</p>
     *
     * @param selfId the bot account id
     */
    @Override
    public synchronized void offline(String selfId) {
        if (session == null) {
            log.warn("Bot offline ignored: {}", selfId);
            return;
        }
        if (!session.selfId().equals(selfId)) {
            log.warn("Bot offline ignored: expected={}, actual={}", session.selfId(), selfId);
            return;
        }
        session = null;
        log.info("Bot offline: {}", selfId);
    }

    // ════ Query ═══════════════════

    /**
     * 一次读取账号与出站端口，避免切换账号时混用两次查询的结果。
     * <p>Reads the account and outbound port together across login transitions.</p>
     *
     * @return the current session, or null when offline
     */
    public synchronized Session current() {
        return session;
    }

    // ════ Records ═════════════════

    public record Session(String selfId, BotClient client) {
    }
}
