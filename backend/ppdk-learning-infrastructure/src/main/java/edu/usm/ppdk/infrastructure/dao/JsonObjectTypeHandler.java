package edu.usm.ppdk.infrastructure.dao;

import org.apache.ibatis.type.BaseTypeHandler;
import org.apache.ibatis.type.JdbcType;
import java.sql.*;

/** PostgreSQL JSONB显式OTHER绑定；不把JSON再次编码为JSON字符串。 */
public final class JsonObjectTypeHandler extends BaseTypeHandler<String> {
    @Override public void setNonNullParameter(PreparedStatement ps, int i, String value, JdbcType jdbcType) throws SQLException {
        ps.setObject(i, value, Types.OTHER);
    }
    @Override public String getNullableResult(ResultSet rs, String column) throws SQLException { return rs.getString(column); }
    @Override public String getNullableResult(ResultSet rs, int column) throws SQLException { return rs.getString(column); }
    @Override public String getNullableResult(CallableStatement cs, int column) throws SQLException { return cs.getString(column); }
}
