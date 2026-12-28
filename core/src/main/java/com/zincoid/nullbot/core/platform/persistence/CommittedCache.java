package com.zincoid.nullbot.core.platform.persistence;

import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

/**
 * 只共享已提交的快照。事务内直接读取当前连接可见的数据。
 * <p>Shares committed snapshots only. Transactional reads bypass the cache.</p>
 */
public final class CommittedCache<K, V> {

    private final Map<K, V> entries = new ConcurrentHashMap<>();

    /**
     * 在事务内直接加载数据，事务外按键复用已提交的快照。
     * <p>Bypasses the cache in a transaction and shares committed snapshots otherwise.</p>
     *
     * @param key    snapshot key
     * @param loader reads the value visible to the caller
     * @return the visible value, or null if the loader finds none
     */
    public V get(K key, Function<K, V> loader) {
        if (TransactionSynchronizationManager.isActualTransactionActive()) return loader.apply(key);
        return entries.computeIfAbsent(key, loader);
    }

    /**
     * 启用事务同步时在提交后移除快照，否则立即移除。
     * <p>Evicts after commit when transaction synchronization is active, or immediately otherwise.</p>
     *
     * @param key snapshot key
     */
    public void invalidate(K key) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            entries.remove(key);
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                entries.remove(key);
            }
        });
    }
}
