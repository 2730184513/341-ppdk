package edu.usm.ppdk.test.integration;

import edu.usm.ppdk.Application;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@EnabledIfEnvironmentVariable(named = "SERVICE_DB_IT", matches = "true")
@ActiveProfiles({"test", "db"})
@SpringBootTest(classes = Application.class)
class DatabaseConnectionTest {
    @Autowired
    private DataSource source;

    @Test
    void postgresqlAndBaselineMigrationAreAvailable() throws Exception {
        try (var connection = source.getConnection(); var statement = connection.createStatement()) {
            assertEquals("PostgreSQL", connection.getMetaData().getDatabaseProductName());
            try (var result = statement.executeQuery("SELECT 1")) {
                assertTrue(result.next());
                assertEquals(1, result.getInt(1));
            }
            try (var result = statement.executeQuery(
                    "SELECT success FROM flyway_schema_history WHERE version = '1'")) {
                assertTrue(result.next());
                assertTrue(result.getBoolean(1));
            }
        }
    }
}
