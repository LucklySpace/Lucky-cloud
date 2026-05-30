package com.xy.lucky.domain.typehandler;

import org.apache.ibatis.type.BaseTypeHandler;
import org.apache.ibatis.type.JdbcType;
import org.apache.ibatis.type.MappedJdbcTypes;
import org.apache.ibatis.type.MappedTypes;
import org.postgresql.util.PGobject;

import java.net.InetAddress;
import java.sql.CallableStatement;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;

/**
 * PostgreSQL {@code inet} ↔ Java {@link String}。
 *
 * <p>JDBC 对 {@code inet} 常以 {@link PGobject}（或 {@link InetAddress}）返回，
 * 直接映射到 {@code String} 可能异常；写入时需绑定为 {@code inet}。
 */
@MappedTypes({String.class})
@MappedJdbcTypes({JdbcType.OTHER, JdbcType.VARCHAR})
public class PgInetStringTypeHandler extends BaseTypeHandler<String> {

    @Override
    public void setNonNullParameter(PreparedStatement ps, int i, String parameter, JdbcType jdbcType)
            throws SQLException {
        String v = parameter.trim();
        if (v.isEmpty()) {
            ps.setNull(i, Types.OTHER);
            return;
        }
        PGobject pg = new PGobject();
        pg.setType("inet");
        pg.setValue(v);
        ps.setObject(i, pg, Types.OTHER);
    }

    @Override
    public String getNullableResult(ResultSet rs, String columnName) throws SQLException {
        return convert(rs.getObject(columnName));
    }

    @Override
    public String getNullableResult(ResultSet rs, int columnIndex) throws SQLException {
        return convert(rs.getObject(columnIndex));
    }

    @Override
    public String getNullableResult(CallableStatement cs, int columnIndex) throws SQLException {
        return convert(cs.getObject(columnIndex));
    }

    private static String convert(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof String s) {
            return s.isEmpty() ? null : s;
        }
        if (value instanceof PGobject pg) {
            String v = pg.getValue();
            return v == null || v.isEmpty() ? null : v;
        }
        if (value instanceof InetAddress ia) {
            String host = ia.getHostAddress();
            int percent = host.indexOf('%');
            String normalized = percent > 0 ? host.substring(0, percent) : host;
            return normalized.isEmpty() ? null : normalized;
        }
        return value.toString();
    }
}
