package com.zincoid.nullbot.core.platform.persistence;

import org.springframework.dao.DataAccessException;
import org.springframework.dao.DuplicateKeyException;

import java.sql.SQLException;

/**
 * 识别 MySQL 和 SQLite 的唯一键冲突，其他约束错误交由调用方处理。
 * <p>Distinguishes duplicate keys from other database constraint violations.
 */
public final class DbErrors {

    private DbErrors() {
    }

    public static boolean isDuplicateKey(DataAccessException failure) {
        if (failure instanceof DuplicateKeyException) return true;
        // SQLite's generic constraint code also covers foreign keys and NOT NULL
        return failure.getMostSpecificCause() instanceof SQLException sql
                && sql.getMessage() != null
                && sql.getMessage().startsWith("[SQLITE_CONSTRAINT_UNIQUE]");
    }
}
