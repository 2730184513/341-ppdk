package edu.usm.ppdk.cases.learning;
import edu.usm.ppdk.api.dto.*;
import edu.usm.ppdk.domain.learning.model.aggregate.AttemptAggregate;
import edu.usm.ppdk.domain.learning.model.valobj.*;
public final class AttemptViews {
    private AttemptViews() { }
    public static CountsResponseDTO counts(CountsVO c) {return new CountsResponseDTO(c.plannedItems(),c.firstSubmitted(),c.firstCorrectUnassisted(),c.resolvedItems(),c.hintedItems(),c.demonstratedItems(),c.skippedItems(),c.unattemptedItems(),c.unfinishedItems(),c.replayCount());}
    public static AttemptReceiptResponseDTO receipt(AttemptAggregate a,boolean replayed) {var r=a.result();return new AttemptReceiptResponseDTO(a.id(),a.contextId().value(),a.studentId().value(),r.state().wireValue(),a.receivedAt(),counts(r.counts()),r.rewardKind()==null?null:r.rewardKind().name(),replayed);}
    public static ItemOutcomeResponseDTO item(ItemOutcomeVO i) {return new ItemOutcomeResponseDTO(i.itemId(),i.outcome().wireValue(),i.firstSubmitted(),i.firstCorrectUnassisted(),i.hinted(),i.demonstrated(),i.replayCount(),i.activeMs());}
}
