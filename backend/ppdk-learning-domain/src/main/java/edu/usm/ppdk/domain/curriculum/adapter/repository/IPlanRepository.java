package edu.usm.ppdk.domain.curriculum.adapter.repository;

import edu.usm.ppdk.domain.curriculum.model.aggregate.LearningPlanAggregate;
import edu.usm.ppdk.types.common.StudentId;
import java.util.Optional;

public interface IPlanRepository {
    Optional<LearningPlanAggregate> findByStudent(StudentId student, boolean forUpdate);
    void appendRevision(LearningPlanAggregate plan, long expectedVersion);
}
