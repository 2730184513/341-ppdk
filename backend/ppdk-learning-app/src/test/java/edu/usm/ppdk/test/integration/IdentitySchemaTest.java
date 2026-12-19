package edu.usm.ppdk.test.integration;

import edu.usm.ppdk.Application;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/** 仅验证实际 PG 约束/版本更新，不代替 MyBatis、认证或 Case 事务测试。 */
@EnabledIfEnvironmentVariable(named = "SERVICE_DB_IT", matches = "true")
@ActiveProfiles({"test", "db"})
@SpringBootTest(classes = Application.class)
class IdentitySchemaTest {
    @Autowired
    private DataSource source;

    @Test
    void v2ExistsAndStudentVersionUpdateDoesNotOverwriteAStaleVersion() throws Exception {
        try (var connection = source.getConnection()) {
            connection.setAutoCommit(false);
            try {
                var teacher = insertTeacher(connection);
                var student = UUID.randomUUID();
                insertStudent(connection, student, teacher, 3);
                try (var update = connection.prepareStatement("UPDATE student_profile SET alias = 'Updated', version = version + 1 WHERE id = ? AND owner_teacher_id = ? AND version = 1")) {
                    update.setObject(1, student);
                    update.setObject(2, teacher);
                    assertEquals(1, update.executeUpdate());
                    assertEquals(0, update.executeUpdate());
                }
                try (var statement = connection.createStatement();
                     var result = statement.executeQuery("SELECT success FROM flyway_schema_history WHERE version = '2'")) {
                    assertTrue(result.next());
                    assertTrue(result.getBoolean(1));
                }
            } finally {
                connection.rollback();
            }
        }
    }

    @Test
    void invalidSettingsAndMissingOwnerAreRejectedByRealConstraints() throws Exception {
        try (var connection = source.getConnection()) {
            connection.setAutoCommit(false);
            try {
                var teacher = insertTeacher(connection);
                var savepoint = connection.setSavepoint();
                assertEquals("23514", assertThrows(SQLException.class,
                        () -> insertStudent(connection, UUID.randomUUID(), teacher, 4)).getSQLState());
                connection.rollback(savepoint);
                assertEquals("23503", assertThrows(SQLException.class,
                        () -> insertStudent(connection, UUID.randomUUID(), UUID.randomUUID(), 3)).getSQLState());
            } finally {
                connection.rollback();
            }
        }
    }

    @Test
    void sessionBindingConstraintRejectsAnonymousWithTeacher() throws Exception {
        try (var connection = source.getConnection()) {
            connection.setAutoCommit(false);
            try {
                var teacher = insertTeacher(connection);
                try (var statement = connection.prepareStatement("INSERT INTO browser_session (id, credential_hash, mode, teacher_id, csrf_secret, created_at, last_seen_at, expires_at) VALUES (?, ?, 'ANONYMOUS', ?, ?, TIMESTAMPTZ '2026-10-15 00:00:00Z', TIMESTAMPTZ '2026-10-15 00:00:00Z', TIMESTAMPTZ '2026-10-15 00:30:00Z')")) {
                    statement.setObject(1, UUID.randomUUID());
                    statement.setString(2, "a".repeat(64));
                    statement.setObject(3, teacher);
                    statement.setString(4, "b".repeat(43));
                    assertEquals("23514", assertThrows(SQLException.class, statement::executeUpdate).getSQLState());
                }
            } finally {
                connection.rollback();
            }
        }
    }

    private UUID insertTeacher(Connection connection) throws SQLException {
        var id = UUID.randomUUID();
        try (var statement = connection.prepareStatement("INSERT INTO teacher (id, username, password_hash, created_at) VALUES (?, ?, 'schema-test-only-not-for-auth', TIMESTAMPTZ '2026-10-15 00:00:00Z')")) {
            statement.setObject(1, id);
            statement.setString(2, "schema-" + id);
            statement.executeUpdate();
        }
        return id;
    }

    private void insertStudent(Connection connection, UUID id, UUID owner, int optionCount) throws SQLException {
        try (var statement = connection.prepareStatement("INSERT INTO student_profile (id, owner_teacher_id, alias, avatar_key, option_count, reward_kind, version, created_at, updated_at) VALUES (?, ?, 'Schema Demo', 'AVATAR_1', ?, 'STAR', 1, TIMESTAMPTZ '2026-10-15 00:00:00Z', TIMESTAMPTZ '2026-10-15 00:00:00Z')")) {
            statement.setObject(1, id);
            statement.setObject(2, owner);
            statement.setInt(3, optionCount);
            statement.executeUpdate();
        }
    }
}
