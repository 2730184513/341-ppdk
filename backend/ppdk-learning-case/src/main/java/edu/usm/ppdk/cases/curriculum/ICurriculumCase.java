package edu.usm.ppdk.cases.curriculum;
import edu.usm.ppdk.api.dto.*;
import java.util.List;
import java.util.UUID;
public interface ICurriculumCase {
    List<ActivitySummaryResponseDTO> listActivities(CallerSecurityDTO caller);
    ActivityDefinitionResponseDTO readActivity(CallerSecurityDTO caller, String activityId, int version);
    PlanResponseDTO readPlan(CallerSecurityDTO caller, UUID studentId);
    PlanResponseDTO replacePlan(CallerSecurityDTO caller, UUID studentId, long expectedVersion, List<PlanEntryDTO> entries);
}
