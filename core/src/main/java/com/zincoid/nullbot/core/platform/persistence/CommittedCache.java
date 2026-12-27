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

    public V get(K key, Function<K, V> loader) {
        if (TransactionSynchronizationManager.isActualTransactionActive()) return loader.apply(key);
        return entries.computeIfAbsent(key, loader);
    }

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
