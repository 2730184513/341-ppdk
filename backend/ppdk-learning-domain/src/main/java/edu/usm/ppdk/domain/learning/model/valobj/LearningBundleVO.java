package edu.usm.ppdk.domain.learning.model.valobj;
import edu.usm.ppdk.domain.curriculum.model.aggregate.ActivityVersionAggregate;
import edu.usm.ppdk.domain.curriculum.model.valobj.ContentResourceVO;
import edu.usm.ppdk.domain.curriculum.model.valobj.ContentRules;
import edu.usm.ppdk.domain.identity.model.valobj.SupportSettingsVO;
import edu.usm.ppdk.types.common.ContextId;
import edu.usm.ppdk.types.exception.BusinessException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
public record LearningBundleVO(ContextId contextId, StudentDisplayVO student, SupportSettingsVO settings,
                                 UUID planRevisionId, List<ActivityVersionAggregate> activities, String bundleDigest) {
    public static final long MAX_TOTAL_RESOURCE_BYTES = 30L * 1024 * 1024;
    public LearningBundleVO {
        Objects.requireNonNull(contextId); Objects.requireNonNull(student); Objects.requireNonNull(settings); Objects.requireNonNull(planRevisionId);
        activities = ContentRules.copy(activities, 1, 3, "activities");
        if (activities.stream().map(a -> a.key().id()).distinct().count() != activities.size()) throw new IllegalArgumentException("Duplicate bundle activity");
        Map<String, ContentResourceVO> uniqueResources = new HashMap<>();
        long totalBytes = 0;
        for (var activity : activities) {
            for (var resource : activity.resources()) {
                var existing = uniqueResources.putIfAbsent(resource.url(), resource);
                if (existing != null) {
                    if (!existing.equals(resource)) {
                        throw BusinessException.invalid("activities", "Conflicting resource identity across bundle activities");
                    }
                } else {
                    totalBytes += resource.bytes();
                }
            }
        }
        if (totalBytes > MAX_TOTAL_RESOURCE_BYTES) {
            throw BusinessException.invalid("activities", "Merged bundle resources exceed 30 MiB");
        }
        bundleDigest = ContentRules.hash(bundleDigest);
    }
    public int bundleVersion() { return 1; }
}
