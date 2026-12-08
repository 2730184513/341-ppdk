package edu.usm.ppdk.domain.learning.model.valobj;
import java.util.Objects;
public record EvidenceEventVO(int seq,EvidenceKindVO kind,EvidenceAnswerVO answer) {
    public EvidenceEventVO {
        Objects.requireNonNull(kind);
        if((kind==EvidenceKindVO.ANSWER)!=(answer!=null))throw EvidenceRules.invalid("events[seq="+seq+"]","Only ANSWER requires and accepts an answer");
    }
}
