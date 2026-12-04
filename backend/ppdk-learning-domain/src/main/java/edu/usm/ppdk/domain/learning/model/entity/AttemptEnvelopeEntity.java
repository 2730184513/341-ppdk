package edu.usm.ppdk.domain.learning.model.entity;
import edu.usm.ppdk.domain.curriculum.model.valobj.ActivityKeyVO;
import edu.usm.ppdk.domain.learning.model.valobj.*;
import edu.usm.ppdk.types.common.ContextId;
import java.time.Instant;
import java.util.*;

/** Terminal evidence frozen by the client. It excludes client scores, rewards, and the server receipt time. */
public record AttemptEnvelopeEntity(UUID attemptId,ContextId contextId,ActivityKeyVO activity,int payloadVersion,UUID deviceId,
                                     Instant startedAt,Instant endedAt,long activeMs,EndReasonVO endReason,List<ItemEvidenceEntity> items) {
    public AttemptEnvelopeEntity {
        Objects.requireNonNull(attemptId);Objects.requireNonNull(contextId);Objects.requireNonNull(activity);Objects.requireNonNull(deviceId);Objects.requireNonNull(endReason);
        if(payloadVersion<1)throw EvidenceRules.invalid("payloadVersion","A positive payload version is required");
        startedAt=EvidenceRules.timestamp(startedAt,"startedAt");endedAt=EvidenceRules.timestamp(endedAt,"endedAt");
        // Wall-clock time may move backward. Verify elapsed time from activeMs and the sum of item durations.
        activeMs=EvidenceRules.duration(activeMs,"activeMs");items=EvidenceRules.copy(items,1,20,"items");
    }
}
