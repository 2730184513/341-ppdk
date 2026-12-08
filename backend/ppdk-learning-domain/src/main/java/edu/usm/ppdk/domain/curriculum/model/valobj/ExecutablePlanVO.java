package edu.usm.ppdk.domain.curriculum.model.valobj;
import edu.usm.ppdk.domain.curriculum.model.aggregate.ActivityVersionAggregate;
import java.util.List;
import java.util.UUID;
public record ExecutablePlanVO(UUID planId, UUID revisionId, List<ActivityVersionAggregate> activities) {
    public ExecutablePlanVO { activities = List.copyOf(activities); }
}
