package edu.usm.ppdk.domain.learning.model.valobj;
import java.util.List;
/** Complete three-card answer. The ORDER replay policy validates content ownership and demonstration rules. */
public record OrderAnswerVO(List<String> orderedCardIds) implements EvidenceAnswerVO {
    public OrderAnswerVO {
        orderedCardIds=EvidenceRules.copy(orderedCardIds,3,3,"answer.orderedCardIds").stream().map(id->EvidenceRules.text(id,"answer.orderedCardIds")).toList();
        if(orderedCardIds.stream().distinct().count()!=3)throw EvidenceRules.invalid("answer.orderedCardIds","Three distinct card identifiers are required");
    }
    public String type() {return "ORDER_STEPS";}
}
