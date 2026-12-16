package edu.usm.ppdk.config;

import org.springframework.core.env.Environment;
import javax.sql.DataSource;
import java.sql.SQLException;

/** 种子开关之外再次核对显式环境及实际数据库/角色，不能仅相信连接字符串。 */
final class DemoSeedGuard {
    private DemoSeedGuard() { }
    static void requireOwnedDatabase(Environment environment,DataSource dataSource) throws SQLException {
        if(!environment.matchesProfiles("dev","test") || environment.matchesProfiles("prod"))
            throw new IllegalStateException("Demo seed requires an explicit demo/test environment without prod");
        try(var connection=dataSource.getConnection()) {
            String catalog=connection.getCatalog(),user=connection.getMetaData().getUserName();
            if(!("ppdk_learning_dev".equals(catalog) && "ppdk_dev".equals(user))
                    && !("ppdk_learning_it".equals(catalog) && "ppdk_it".equals(user)))
                throw new IllegalStateException("Demo seed requires the project-owned demo/test database and role");
        }
    }
}
