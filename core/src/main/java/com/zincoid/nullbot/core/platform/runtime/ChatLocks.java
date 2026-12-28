package com.zincoid.nullbot.core.platform.runtime;

import java.util.Objects;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Supplier;

/**
 * 用固定数量的锁串行化同一会话的操作，避免长期保留每个会话 ID。
 * <p>Serializes work per chat without retaining chat ids. Each instance has independent stripes.</p>
 */
public final class ChatLocks {

    private final ReentrantLock[] locks = new ReentrantLock[64];

    public ChatLocks() {
        for (int i = 0; i < locks.length; i++) {
            locks[i] = new ReentrantLock();
        }
    }

    /**
     * 仅在当前实例的锁内执行。模型对话和历史存取各自持有一份，慢请求不会占用历史锁。
     * <p>Runs under a local stripe. Model turns and history access use separate instances.</p>
     *
     * @param chatId the composite chat id
     * @param action the work to perform
     * @param <T>    the result type
     * @return the result of the action
     */
    public <T> T call(String chatId, Supplier<T> action) {
        ReentrantLock lock = locks[Math.floorMod(Objects.hashCode(chatId), locks.length)];
        lock.lock();
        try {
            return action.get();
        } finally {
            lock.unlock();
        }
    }
}
