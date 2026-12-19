package edu.usm.ppdk.types;

import edu.usm.ppdk.types.common.StudentId;
import edu.usm.ppdk.types.common.TeacherId;
import edu.usm.ppdk.types.exception.BusinessException;
import org.junit.jupiter.api.Test;

import java.util.HashMap;

import static org.junit.jupiter.api.Assertions.*;

class SharedValuesTest {
    @Test
    void identifiersCannotContainMissingIdentity() {
        assertThrows(NullPointerException.class, () -> new StudentId(null));
        assertThrows(NullPointerException.class, () -> new TeacherId(null));
    }

    @Test
    void fieldErrorsAreAnImmutableSnapshotWithoutHttpCoupling() {
        var errors = new HashMap<String, String>();
        errors.put("alias", "Alias is required");
        var failure = new BusinessException("VALIDATION_FAILED", "Invalid profile", errors);
        errors.clear();
        assertEquals("Alias is required", failure.fieldErrors().get("alias"));
        assertThrows(UnsupportedOperationException.class, () -> failure.fieldErrors().clear());
        assertThrows(IllegalArgumentException.class, () -> new BusinessException(" ", "Invalid code"));
    }
}
