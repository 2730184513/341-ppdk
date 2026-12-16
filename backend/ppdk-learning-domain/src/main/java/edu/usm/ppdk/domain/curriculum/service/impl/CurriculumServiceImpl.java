package edu.usm.ppdk.domain.curriculum.service.impl;

import edu.usm.ppdk.domain.curriculum.adapter.repository.IActivityVersionRepository;
import edu.usm.ppdk.domain.curriculum.adapter.repository.IPlanRepository;
import edu.usm.ppdk.domain.curriculum.model.aggregate.ActivityVersionAggregate;
import edu.usm.ppdk.domain.curriculum.model.aggregate.LearningPlanAggregate;
import edu.usm.ppdk.domain.curriculum.model.entity.PlanRevisionEntity;
import edu.usm.ppdk.domain.curriculum.model.valobj.ActivityKeyVO;
import edu.usm.ppdk.domain.curriculum.model.valobj.ActivitySummaryVO;
import edu.usm.ppdk.domain.curriculum.model.valobj.PlanViewVO;
import edu.usm.ppdk.domain.curriculum.model.valobj.ExecutablePlanVO;
import edu.usm.ppdk.domain.curriculum.service.ICurriculumService;
import edu.usm.ppdk.domain.identity.model.valobj.OwnedStudentSnapshotVO;
import edu.usm.ppdk.types.common.StudentId;
import edu.usm.ppdk.types.exception.BusinessException;
import java.time.Clock;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

public final class CurriculumServiceImpl implements ICurriculumService {
    private final IPlanRepository plans;
    private final IActivityVersionRepository activities;
    private final Clock clock;
    public CurriculumServiceImpl(IPlanRepository plans, IActivityVersionRepository activities, Clock clock) {
        this.plans = plans; this.activities = activities; this.clock = clock;
    }
    public List<ActivityVersionAggregate> listActivities() { return List.copyOf(activities.findAll()); }
    public List<ActivitySummaryVO> listActivitySummaries() { return List.copyOf(activities.findAllSummaries()); }
    public ActivityVersionAggregate readActivity(ActivityKeyVO key) {
        return activities.findByKey(key).orElseThrow(() -> new BusinessException("ACTIVITY_NOT_FOUND", "Activity version was not found"));
    }
    public PlanViewVO readCurrentPlan(StudentId student) {
        return plans.findByStudent(student, false).map(PlanViewVO::from).orElseGet(() -> PlanViewVO.empty(student));
    }
    public ExecutablePlanVO requireCurrentExecutablePlan(OwnedStudentSnapshotVO student, UUID revisionId, long profileVersion) {
        if (student.archived()) throw new BusinessException("STUDENT_ARCHIVED", "Archived students cannot start learning");
        var current = readCurrentPlan(student.id());
        if (student.version() != profileVersion || !revisionId.equals(current.revisionId())) {
            throw new BusinessException("CONTEXT_STALE", "Current profile or plan no longer matches preparation");
        }
        return new ExecutablePlanVO(current.planId(), current.revisionId(), current.entries().stream().map(this::readActivity).toList());
    }
    public PlanViewVO replacePlan(OwnedStudentSnapshotVO student, long expectedVersion, List<ActivityKeyVO> entries) {
        if (student.archived()) throw new BusinessException("STUDENT_ARCHIVED", "Archived students cannot receive a new plan");
        var before = plans.findByStudent(student.id(), true);
        long currentVersion = before.map(LearningPlanAggregate::version).orElse(0L);
        if (expectedVersion != currentVersion) throw new BusinessException("VERSION_MISMATCH", "Plan version does not match");
        var validated = PlanRevisionEntity.validateEntries(entries);
        for (var entry : validated) readActivity(entry);
        var now = clock.instant().truncatedTo(ChronoUnit.MILLIS);
        var planId = before.map(LearningPlanAggregate::id).orElseGet(UUID::randomUUID);
        var revision = new PlanRevisionEntity(UUID.randomUUID(), planId, Math.incrementExact(currentVersion), now, validated);
        var after = new LearningPlanAggregate(planId, student.id(), revision.revisionNumber(), revision,
                before.map(LearningPlanAggregate::createdAt).orElse(now), now);
        plans.appendRevision(after, expectedVersion);
        return PlanViewVO.from(after);
    }
}
