package edu.usm.ppdk.config;

import org.junit.jupiter.api.Test;
import org.springframework.core.env.StandardEnvironment;
import javax.sql.DataSource;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.jupiter.api.Assertions.*;

/** 仅验证显式开关之外的配置门禁；模拟metadata不充当真实数据库/种子集成证明。 */
class DemoSeedGuardTest {
    @Test void missingOrProdProfilesRejectBeforeOpeningConnection() {
        for(var profiles:new String[][]{{},{"prod"},{"dev","prod"},{"test","prod"},{"db"}}) {
            var calls=new AtomicInteger();var source=source("ppdk_learning_dev","ppdk_dev",calls);
            assertThrows(IllegalStateException.class,()->DemoSeedGuard.requireOwnedDatabase(environment(profiles),source));assertEquals(0,calls.get());
        }
    }
    @Test void unownedCatalogOrRoleRejectEvenWithDevProfile() {
        for(var pair:new String[][]{{"other","ppdk_dev"},{"ppdk_learning_dev","other"},{"ppdk_learning_it","other"}})
            assertThrows(IllegalStateException.class,()->DemoSeedGuard.requireOwnedDatabase(environment("dev"),source(pair[0],pair[1],new AtomicInteger())));
    }
    @Test void mismatchedOwnedCatalogRolePairsReject() {
        for(var pair:new String[][]{{"ppdk_learning_dev","ppdk_it"},{"ppdk_learning_it","ppdk_dev"}})
            assertThrows(IllegalStateException.class,()->DemoSeedGuard.requireOwnedDatabase(environment("test"),source(pair[0],pair[1],new AtomicInteger())));
    }
    @Test void exactOwnedPairsAndExplicitDemoProfilesPass() throws Exception {
        for(var pair:new String[][]{{"ppdk_learning_dev","ppdk_dev"},{"ppdk_learning_it","ppdk_it"}}) {
            var calls=new AtomicInteger();DemoSeedGuard.requireOwnedDatabase(environment("test","db"),source(pair[0],pair[1],calls));assertEquals(1,calls.get());
        }
    }
    private StandardEnvironment environment(String...profiles){var e=new StandardEnvironment();e.setActiveProfiles(profiles);return e;}
    @SuppressWarnings("unchecked")
    private <T>T proxy(Class<T> type,java.lang.reflect.InvocationHandler handler){return (T)Proxy.newProxyInstance(type.getClassLoader(),new Class<?>[]{type},handler);}
    private DataSource source(String catalog,String role,AtomicInteger opened) {
        DatabaseMetaData metadata=proxy(DatabaseMetaData.class,(p,m,a)->{if(m.getName().equals("getUserName"))return role;throw new UnsupportedOperationException(m.getName());});
        Connection connection=proxy(Connection.class,(p,m,a)->switch(m.getName()){case "getCatalog"->catalog;case "getMetaData"->metadata;case "close"->null;default->throw new UnsupportedOperationException(m.getName());});
        return proxy(DataSource.class,(p,m,a)->{if(m.getName().equals("getConnection")){opened.incrementAndGet();return connection;}throw new UnsupportedOperationException(m.getName());});
    }
}
