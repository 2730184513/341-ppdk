package edu.usm.ppdk.infrastructure.adapter.repository;
import edu.usm.ppdk.domain.identity.model.valobj.RewardKindVO;
import edu.usm.ppdk.domain.learning.adapter.port.ILearningBundlePort;
import edu.usm.ppdk.domain.learning.adapter.repository.IAttemptRepository;
import edu.usm.ppdk.domain.learning.model.aggregate.AttemptAggregate;
import edu.usm.ppdk.domain.learning.model.valobj.*;
import edu.usm.ppdk.domain.reporting.model.valobj.AttemptDetailVO;
import edu.usm.ppdk.infrastructure.adapter.port.AttemptDocumentPort;
import edu.usm.ppdk.infrastructure.dao.*;
import edu.usm.ppdk.infrastructure.dao.po.*;
import edu.usm.ppdk.types.common.*;
import edu.usm.ppdk.types.exception.StorageFailure;
import java.util.*;

/** 一个Case事务内插入全部行；报告明细为单statement投影，不重放旧事件。 */
public final class AttemptRepository implements IAttemptRepository {
    private final IAttemptDao dao;private final AttemptDocumentPort documents;private final LearningContextRecords contexts;
    public AttemptRepository(IAttemptDao dao,AttemptDocumentPort documents,ILearningBundlePort bundles) {this.dao=dao;this.documents=documents;this.contexts=new LearningContextRecords(bundles);}
    public Optional<AttemptReferenceVO> reference(UUID id) {
        return Optional.ofNullable(RepositoryCalls.run(()->dao.reference(id.toString()))).map(p->new AttemptReferenceVO(UUID.fromString(p.id()),new ContextId(UUID.fromString(p.contextId())),new StudentId(UUID.fromString(p.studentId())),new TeacherId(UUID.fromString(p.ownerTeacherId()))));
    }
    public Optional<AttemptAggregate> find(UUID id) {return Optional.ofNullable(RepositoryCalls.run(()->dao.find(id.toString(),null,false))).map(this::domain);}
    public Optional<AttemptDetailVO> detail(TeacherId owner,UUID id) {
        return Optional.ofNullable(RepositoryCalls.run(()->dao.find(id.toString(),owner.value().toString(),true))).map(p->{
            try{return new AttemptDetailVO(domain(p),contexts.readJson(p.contextJson()));}
            catch(RuntimeException invalid){throw new IllegalStateException("Stored attempt detail is invalid",invalid);}
        });
    }
    public void insert(AttemptAggregate value) {
        var result=value.result();var e=result.evidence();var canonical=documents.canonicalize(e);
        if(!canonical.equals(value.canonical()))throw new IllegalArgumentException("Canonical document does not match validated evidence");
        var po=new AttemptPO(value.id().toString(),value.contextId().value().toString(),value.studentId().value().toString(),value.ownerTeacherId().value().toString(),e.activity().id(),e.activity().version(),
                e.deviceId().toString(),e.payloadVersion(),e.startedAt(),e.endedAt(),value.receivedAt(),e.activeMs(),e.endReason().name(),result.state().wireValue(),canonical.text(),canonical.sha256(),canonical.text(),documents.writeCounts(result.counts()),result.rewardKind()==null?null:result.rewardKind().name(),null,null);
        // 必须识别实际主键诊断；触发器或后续新增约束的23505不属于幂等竞争。
        if(RepositoryCalls.run(()->dao.insert(po),StorageFailure.ConflictTarget.ATTEMPT_ID,"attempt_pkey")!=1)throw new IllegalStateException("Attempt insert failed");
        var itemRows=new ArrayList<ItemResultPO>(result.items().size());
        for(int i=0;i<result.items().size();i++) {
            var item=result.items().get(i);var raw=e.items().get(i);
            itemRows.add(new ItemResultPO(value.id().toString(),item.itemId(),i+1,raw.visited(),item.outcome().wireValue(),item.firstSubmitted(),item.firstCorrectUnassisted(),item.hinted(),item.demonstrated(),item.replayCount(),item.activeMs(),documents.writeItem(raw)));
        }
        if(!itemRows.isEmpty() && RepositoryCalls.run(()->dao.insertItems(itemRows))!=itemRows.size())throw new IllegalStateException("Item result batch insert failed");
        if(result.rewardKind()!=null && RepositoryCalls.run(()->dao.insertReward(value.id().toString(),result.rewardKind().name(),value.receivedAt()))!=1)throw new IllegalStateException("Reward insert failed");
    }
    private AttemptAggregate domain(AttemptPO p) {
        try {
            var e=documents.read(p.canonicalPayload());var canonical=documents.canonicalize(e);
            if(!canonical.text().equals(p.canonicalPayload()) || !canonical.sha256().equals(p.payloadHash()) || !documents.sameJson(p.canonicalPayload(),p.evidenceJson())
                    || !e.attemptId().toString().equals(p.id()) || !e.contextId().value().toString().equals(p.contextId()) || !e.activity().id().equals(p.activityId()) || e.activity().version()!=p.activityVersion()
                    || !e.deviceId().toString().equals(p.deviceId()) || e.payloadVersion()!=p.payloadVersion() || !e.startedAt().equals(p.startedAt()) || !e.endedAt().equals(p.endedAt()) || e.activeMs()!=p.activeMs() || !e.endReason().name().equals(p.endReason()))throw new IllegalStateException("Stored evidence metadata mismatch");
            var result=new ValidatedAttemptVO(e,documents.readOutcomes(p.itemsJson(),e),documents.readCounts(p.countsJson()),AttemptStateVO.valueOf(p.state().toUpperCase(Locale.ROOT)),p.rewardKind()==null?null:RewardKindVO.valueOf(p.rewardKind()));
            return new AttemptAggregate(new TeacherId(UUID.fromString(p.ownerTeacherId())),new StudentId(UUID.fromString(p.studentId())),result,canonical,p.receivedAt());
        } catch(RuntimeException invalid){throw new IllegalStateException("Stored attempt is invalid",invalid);}
    }
}
