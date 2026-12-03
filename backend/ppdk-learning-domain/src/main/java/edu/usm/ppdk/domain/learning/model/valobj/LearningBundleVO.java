package edu.usm.ppdk.domain.learning.model.valobj;
import edu.usm.ppdk.domain.curriculum.model.aggregate.ActivityVersionAggregate;
import edu.usm.ppdk.domain.curriculum.model.valobj.ContentRules;
import edu.usm.ppdk.domain.identity.model.valobj.SupportSettingsVO;
import edu.usm.ppdk.types.common.ContextId;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
public record LearningBundleVO(ContextId contextId, StudentDisplayVO student, SupportSettingsVO settings,
                                 UUID planRevisionId, List<ActivityVersionAggregate> activities, String bundleDigest) {
    public LearningBundleVO {
        Objects.requireNonNull(contextId); Objects.requireNonNull(student); Objects.requireNonNull(settings); Objects.requireNonNull(planRevisionId);
        activities = ContentRules.copy(activities, 1, 3, "activities");
        if (activities.stream().map(a -> a.key().id()).distinct().count() != activities.size()) throw new IllegalArgumentException("Duplicate bundle activity");
        bundleDigest = ContentRules.hash(bundleDigest);
    }
    public int bundleVersion() { return 1; }
}
