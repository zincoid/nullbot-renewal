package com.zincoid.nullbot.core.bot.account;

import com.zincoid.nullbot.api.exception.BotException;
import com.zincoid.nullbot.spi.port.BotClient;
import com.zincoid.nullbot.spi.port.BotLifecycle;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * 维护当前唯一在线的机器人账号及其出站客户端。
 * <p>Tracks the single online bot account and its outbound client.
 */
@Slf4j
@Component
public class BotSessionHolder implements BotLifecycle {

    private Session session;

    /**
     * 建立在线会话，已有会话时拒绝重复上线。
     * <p>Starts a session and rejects login attempts while a session is active.
     *
     * @param selfId the bot account id
     * @param client the outbound port for this account
     */
    @Override
    public synchronized void online(String selfId, BotClient client) {
        if (session != null) throw BotException.conflict("Bot already online: " + session.selfId());
        session = new Session(selfId, client);
        log.info("Bot online: {}", selfId);
    }

    /**
     * 仅在账号匹配时清除当前会话。
     * <p>Clears the current session only if the account matches.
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

    /**
     * 一次读取账号与出站端口，避免切换账号时混用两次查询的结果。
     * <p>Reads the account and outbound port together across login transitions.
     *
     * @return the current session, or null when offline
     */
    public synchronized Session current() {
        return session;
    }

    public record Session(String selfId, BotClient client) {
    }
}
