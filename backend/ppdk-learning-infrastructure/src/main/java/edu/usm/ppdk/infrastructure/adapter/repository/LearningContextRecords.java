package edu.usm.ppdk.infrastructure.adapter.repository;
import edu.usm.ppdk.domain.learning.adapter.port.ILearningBundlePort;
import edu.usm.ppdk.domain.learning.model.aggregate.LearningContextAggregate;
import edu.usm.ppdk.domain.learning.model.valobj.*;
import edu.usm.ppdk.infrastructure.dao.po.LearningContextPO;
import edu.usm.ppdk.types.common.*;
import java.util.*;
import java.time.Instant;
import tools.jackson.databind.json.JsonMapper;
/** Map context rows to snapshots for read-only projections without calling a DAO. */
public final class LearningContextRecords {
    private final ILearningBundlePort bundles;
    private final JsonMapper json=JsonMapper.builder().build();
    public LearningContextRecords(ILearningBundlePort bundles) {this.bundles=bundles;}
    public LearningContextAggregate readJson(String text) {
        var m=json.readValue(text,Map.class);
        return domain(new LearningContextPO((String)m.get("id"),(String)m.get("owner_teacher_id"),(String)m.get("student_id"),(String)m.get("plan_id"),(String)m.get("plan_revision_id"),
                ((Number)m.get("profile_version")).longValue(),(String)m.get("status"),(String)m.get("device_id"),(String)m.get("prepare_payload"),json.writeValueAsString(m.get("bundle_json")),(String)m.get("bundle_digest"),
                instant(m.get("created_at")),instant(m.get("activated_at")),instant(m.get("closed_at"))));
    }
    private Instant instant(Object value) {return value==null?null:Instant.parse((String)value);}
    public LearningContextPO po(LearningContextAggregate c) {
        var p=c.preparation();return new LearningContextPO(p.contextId().value().toString(),c.ownerTeacherId().value().toString(),p.studentId().value().toString(),c.planId().toString(),
                p.planRevisionId().toString(),p.expectedProfileVersion(),c.status().name(),p.deviceId().toString(),c.canonicalPrepare(),bundles.write(c.bundle()),c.bundle().bundleDigest(),c.createdAt(),c.activatedAt(),c.closedAt());
    }
    public LearningContextAggregate domain(LearningContextPO p) {
        try {
            var preparation=bundles.readPrepare(p.preparePayload());var bundle=bundles.read(p.bundleJson());
            if(!bundles.canonicalPrepare(preparation).equals(p.preparePayload()) || !preparation.contextId().value().toString().equals(p.id())
                    || !preparation.studentId().value().toString().equals(p.studentId()) || !preparation.planRevisionId().toString().equals(p.planRevisionId())
                    || preparation.expectedProfileVersion()!=p.profileVersion() || !preparation.deviceId().toString().equals(p.deviceId())
                    || !bundle.bundleDigest().equals(p.bundleDigest()))throw new IllegalStateException("Stored context metadata mismatch");
            return new LearningContextAggregate(preparation,new TeacherId(UUID.fromString(p.ownerTeacherId())),UUID.fromString(p.planId()),p.preparePayload(),bundle,
                    ContextStatusVO.valueOf(p.status()),p.createdAt(),p.activatedAt(),p.closedAt());
        }catch(RuntimeException corrupt){throw new IllegalStateException("Stored context snapshot is invalid",corrupt);}
    }
}
