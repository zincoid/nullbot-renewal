package com.zincoid.nullbot.core.platform.persistence;

import lombok.RequiredArgsConstructor;
import org.apache.ibatis.type.BaseTypeHandler;
import org.apache.ibatis.type.JdbcType;

import java.sql.CallableStatement;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.function.IntFunction;
import java.util.function.ToIntFunction;

/**
 * 按公共枚举的业务数值读写数据库，保留 SQL NULL 与数值零的区别。
 * <p>Maps public enums by their numeric codes and keeps SQL NULL distinct from zero.</p>
 *
 * @param <E> the enum type
 */
@RequiredArgsConstructor
public final class EnumValueTypeHandler<E extends Enum<E>> extends BaseTypeHandler<E> {

    private final ToIntFunction<E> toValue;
    private final IntFunction<E> fromValue;

    @Override
    public void setNonNullParameter(PreparedStatement statement, int index, E value, JdbcType jdbcType)
            throws SQLException {
        statement.setInt(index, toValue.applyAsInt(value));
    }

    @Override
    public E getNullableResult(ResultSet result, String column) throws SQLException {
        int value = result.getInt(column);
        return result.wasNull() ? null : fromValue.apply(value);
    }

    @Override
    public E getNullableResult(ResultSet result, int index) throws SQLException {
        int value = result.getInt(index);
        return result.wasNull() ? null : fromValue.apply(value);
    }

    @Override
    public E getNullableResult(CallableStatement statement, int index) throws SQLException {
        int value = statement.getInt(index);
        return statement.wasNull() ? null : fromValue.apply(value);
    }
}
