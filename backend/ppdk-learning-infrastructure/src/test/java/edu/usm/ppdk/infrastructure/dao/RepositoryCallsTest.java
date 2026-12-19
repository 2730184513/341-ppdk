package edu.usm.ppdk.infrastructure.dao;

import edu.usm.ppdk.types.exception.StorageFailure;
import org.junit.jupiter.api.Test;
import java.sql.SQLException;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class RepositoryCallsTest {
    @Test void mapsPostgresTransientAvailabilitySqlStatesToUnavailable() {
        for (String sqlState : List.of("08001", "08006", "40003", "53300", "57P01", "57P02", "57P03", "57014")) {
            var failure = assertThrows(StorageFailure.class, () -> RepositoryCalls.run(() -> {
                throw new RuntimeException(new SQLException("Simulated PG fault", sqlState));
            }));
            assertEquals(StorageFailure.Kind.UNAVAILABLE, failure.kind(), "Expected UNAVAILABLE for SQLState " + sqlState);
        }
    }

    @Test void preservesRetryableConflictAndOtherClassification() {
        for (String sqlState : List.of("40P01", "40001", "55P03")) {
            var failure = assertThrows(StorageFailure.class, () -> RepositoryCalls.run(() -> {
                throw new RuntimeException(new SQLException("Lock/serialization fault", sqlState));
            }));
            assertEquals(StorageFailure.Kind.RETRYABLE, failure.kind());
        }
        var conflict = assertThrows(StorageFailure.class, () -> RepositoryCalls.run(() -> {
            throw new RuntimeException(new SQLException("Duplicate key", "23505"));
        }));
        assertEquals(StorageFailure.Kind.CONFLICT, conflict.kind());
        var other = assertThrows(StorageFailure.class, () -> RepositoryCalls.run(() -> {
            throw new RuntimeException(new SQLException("Constraint violation", "23514"));
        }));
        assertEquals(StorageFailure.Kind.OTHER, other.kind());
    }
}
