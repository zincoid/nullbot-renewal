package com.zincoid.nullbot.core.platform.persistence;

import org.springframework.dao.DataAccessException;
import org.springframework.dao.DuplicateKeyException;

import java.sql.SQLException;

/**
 * 识别 MySQL 和 SQLite 的唯一键冲突，其他约束错误交由调用方处理。
 * <p>Distinguishes duplicate keys from other database constraint violations.</p>
 */
public final class DbErrors {

    private DbErrors() {
    }

    public static boolean isDuplicateKey(DataAccessException failure) {
        if (failure instanceof DuplicateKeyException) return true;
        // SQLite JDBC 的通用错误码不足以区分唯一键、外键和非空约束。
        return failure.getMostSpecificCause() instanceof SQLException sql
                && sql.getMessage() != null
                && sql.getMessage().startsWith("[SQLITE_CONSTRAINT_UNIQUE]");
    }
}
