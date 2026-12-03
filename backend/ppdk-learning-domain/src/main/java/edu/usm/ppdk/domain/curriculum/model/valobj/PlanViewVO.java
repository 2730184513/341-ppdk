package edu.usm.ppdk.domain.curriculum.model.valobj;

import edu.usm.ppdk.domain.curriculum.model.aggregate.LearningPlanAggregate;
import edu.usm.ppdk.types.common.StudentId;
import java.util.List;
import java.util.UUID;

public record PlanViewVO(UUID planId, StudentId studentId, long version, UUID revisionId, List<ActivityKeyVO> entries) {
    public PlanViewVO { entries = List.copyOf(entries); }
    public static PlanViewVO empty(StudentId student) { return new PlanViewVO(null, student, 0, null, List.of()); }
    public static PlanViewVO from(LearningPlanAggregate plan) {
        return new PlanViewVO(plan.id(), plan.studentId(), plan.version(), plan.current().id(), plan.current().entries());
    }
}
