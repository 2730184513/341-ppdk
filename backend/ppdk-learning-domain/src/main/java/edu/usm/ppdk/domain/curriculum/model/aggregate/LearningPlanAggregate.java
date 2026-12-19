package edu.usm.ppdk.domain.curriculum.model.aggregate;

import edu.usm.ppdk.domain.curriculum.model.entity.PlanRevisionEntity;
import edu.usm.ppdk.types.common.StudentId;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** 已持久化计划必须非空；version0只在仓储首次插入事务内部暂存。 */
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
