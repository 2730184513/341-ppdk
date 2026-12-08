package edu.usm.ppdk.domain.curriculum.model.aggregate;

import edu.usm.ppdk.domain.curriculum.model.entity.PlanRevisionEntity;
import edu.usm.ppdk.types.common.StudentId;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** A persisted plan must contain entries. Version zero exists only inside the repository's first-insert transaction. */
public record LearningPlanAggregate(UUID id, StudentId studentId, long version, PlanRevisionEntity current,
                                     Instant createdAt, Instant updatedAt) {
    public LearningPlanAggregate {
        Objects.requireNonNull(id); Objects.requireNonNull(studentId); Objects.requireNonNull(current);
        Objects.requireNonNull(createdAt); Objects.requireNonNull(updatedAt);
        if (version < 1 || current.revisionNumber() != version || !current.planId().equals(id)
                || updatedAt.isBefore(createdAt) || !current.createdAt().equals(updatedAt)) {
            throw new IllegalArgumentException("Invalid persisted learning plan snapshot");
        }
    }
}
