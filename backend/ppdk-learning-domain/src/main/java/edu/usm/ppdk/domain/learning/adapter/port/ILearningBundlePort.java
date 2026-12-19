package edu.usm.ppdk.domain.learning.adapter.port;
import edu.usm.ppdk.domain.curriculum.model.aggregate.ActivityVersionAggregate;
import edu.usm.ppdk.domain.curriculum.model.valobj.ExecutablePlanVO;
import edu.usm.ppdk.domain.identity.model.valobj.OwnedStudentSnapshotVO;
import edu.usm.ppdk.domain.learning.model.entity.PrepareContextCommandEntity;
import edu.usm.ppdk.domain.learning.model.valobj.LearningBundleVO;
import java.util.List;
public interface ILearningBundlePort {
    String canonicalPrepare(PrepareContextCommandEntity command);
    PrepareContextCommandEntity readPrepare(String canonical);
    LearningBundleVO freeze(PrepareContextCommandEntity command, OwnedStudentSnapshotVO profile, ExecutablePlanVO plan);
    String write(LearningBundleVO bundle);
    LearningBundleVO read(String json);
    void verifyActivities(List<ActivityVersionAggregate> activities);
    void verifyResources(LearningBundleVO bundle);
}
