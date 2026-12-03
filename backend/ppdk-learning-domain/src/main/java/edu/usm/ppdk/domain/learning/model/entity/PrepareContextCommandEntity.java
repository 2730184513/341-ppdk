package edu.usm.ppdk.domain.learning.model.entity;
import edu.usm.ppdk.types.common.ContextId;
import edu.usm.ppdk.types.common.StudentId;
import edu.usm.ppdk.types.exception.BusinessException;
import java.util.Objects;
import java.util.UUID;
public record PrepareContextCommandEntity(ContextId contextId, StudentId studentId, UUID planRevisionId,
                                           long expectedProfileVersion, UUID deviceId) {
    public PrepareContextCommandEntity {
        Objects.requireNonNull(contextId); Objects.requireNonNull(studentId); Objects.requireNonNull(planRevisionId); Objects.requireNonNull(deviceId);
        if (expectedProfileVersion < 1) throw BusinessException.invalid("expectedProfileVersion", "A positive profile version is required");
    }
}
