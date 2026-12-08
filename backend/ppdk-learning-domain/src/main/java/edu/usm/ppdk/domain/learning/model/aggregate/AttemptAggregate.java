package edu.usm.ppdk.domain.learning.model.aggregate;
import edu.usm.ppdk.domain.learning.model.valobj.*;
import edu.usm.ppdk.types.common.*;
import edu.usm.ppdk.types.exception.BusinessException;
import java.time.Instant;
import java.util.*;
/** A terminal attempt and its item outcomes and reward eligibility share one transaction. Reading it again does not revalidate the old events. */
public record AttemptAggregate(TeacherId ownerTeacherId,StudentId studentId,ValidatedAttemptVO result,
                                CanonicalEvidenceVO canonical,Instant receivedAt) {
    public AttemptAggregate {
        Objects.requireNonNull(ownerTeacherId);Objects.requireNonNull(studentId);Objects.requireNonNull(result);Objects.requireNonNull(canonical);Objects.requireNonNull(receivedAt);
        if(receivedAt.getNano()%1_000_000!=0 || result.items().size()!=result.evidence().items().size())throw new IllegalArgumentException("Invalid stored attempt");
        for(int i=0;i<result.items().size();i++) {
            var outcome=result.items().get(i);var evidence=result.evidence().items().get(i);
            if(!outcome.itemId().equals(evidence.itemId()) || outcome.activeMs()!=evidence.activeMs())throw new IllegalArgumentException("Stored item/evidence mismatch");
        }
    }
    public UUID id() {return result.evidence().attemptId();}
    public ContextId contextId() {return result.evidence().contextId();}
    public void requireSameContent(CanonicalEvidenceVO incoming) {
        if(!canonical.sha256().equals(incoming.sha256()) || !canonical.text().equals(incoming.text()))throw new BusinessException("ATTEMPT_CONFLICT","Attempt ID is bound to different frozen evidence");
    }
}
