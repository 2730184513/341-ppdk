package edu.usm.ppdk.infrastructure.adapter.repository;

import edu.usm.ppdk.domain.curriculum.adapter.repository.IActivityImportRepository;
import edu.usm.ppdk.domain.curriculum.adapter.repository.IActivityVersionRepository;
import edu.usm.ppdk.domain.curriculum.model.aggregate.ActivityVersionAggregate;
import edu.usm.ppdk.domain.curriculum.model.valobj.ActivityKeyVO;
import edu.usm.ppdk.domain.curriculum.model.valobj.ActivitySummaryVO;
import edu.usm.ppdk.infrastructure.adapter.port.ActivityDefinitionCodec;
import edu.usm.ppdk.infrastructure.dao.ICurriculumDao;
import edu.usm.ppdk.infrastructure.dao.RepositoryCalls;
import edu.usm.ppdk.infrastructure.dao.po.ActivityVersionPO;
import edu.usm.ppdk.types.exception.BusinessException;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

public final class ActivityVersionRepository implements IActivityVersionRepository, IActivityImportRepository {
    private final ICurriculumDao dao;
    private final ActivityDefinitionCodec codec;
    public ActivityVersionRepository(ICurriculumDao dao, ActivityDefinitionCodec codec) { this.dao = dao; this.codec = codec; }
    public Optional<ActivityVersionAggregate> findByKey(ActivityKeyVO key) {
        return Optional.ofNullable(RepositoryCalls.run(() -> dao.findActivity(key.id(), key.version()))).map(this::domain);
    }
    public List<ActivityVersionAggregate> findAll() {
        return RepositoryCalls.run(dao::listActivities).stream().map(this::domain).toList();
    }
    public List<ActivitySummaryVO> findAllSummaries() {
        return RepositoryCalls.run(dao::listActivitySummaries).stream()
                .map(p -> new ActivitySummaryVO(new ActivityKeyVO(p.activityId(), p.version()),
                        p.title(), p.type(), p.schemaVersion(), p.locale(), p.itemCount(), p.digest()))
                .toList();
    }
    public void insertImmutable(ActivityVersionAggregate activity, Instant now) {
        String json = codec.write(activity);
        if (!codec.digest(activity).equals(activity.digest())) throw BusinessException.invalid("digest", "Content digest does not match");
        var po = new ActivityVersionPO(activity.key().id(), activity.key().version(), activity.type(), activity.schemaVersion(),
                activity.locale(), activity.title(), activity.itemCount(), json, activity.digest(), now);
        int inserted = RepositoryCalls.run(() -> dao.insertActivity(po));
        if (inserted == 0) {
            var before = findByKey(activity.key()).orElseThrow(() -> new IllegalStateException("Existing content disappeared"));
            if (!before.digest().equals(activity.digest()) || !codec.write(before).equals(json)) {
                throw new BusinessException("CONTENT_VERSION_CONFLICT", "Existing content version has different immutable content");
            }
        } else if (inserted != 1) throw new IllegalStateException("Unexpected content insert count");
    }
    private ActivityVersionAggregate domain(ActivityVersionPO p) {
        ActivityVersionAggregate value;
        try { value = codec.read(p.definitionJson()); }
        catch (BusinessException invalidStoredContent) {
            throw new IllegalStateException("Stored content definition is invalid", invalidStoredContent);
        }
        if (!value.key().equals(new ActivityKeyVO(p.activityId(), p.version())) || !value.type().equals(p.type())
                || value.schemaVersion()!=p.schemaVersion() || !value.locale().equals(p.locale())
                || !value.title().equals(p.title()) || value.itemCount()!=p.itemCount() || !value.digest().equals(p.digest())) {
            throw new IllegalStateException("Stored content metadata disagrees with its definition");
        }
        return value;
    }
}
