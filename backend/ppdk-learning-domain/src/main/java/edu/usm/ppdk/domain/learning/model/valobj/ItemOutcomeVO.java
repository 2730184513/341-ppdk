package edu.usm.ppdk.domain.learning.model.valobj;
import java.util.Objects;
public record ItemOutcomeVO(String itemId,OutcomeKindVO outcome,boolean firstSubmitted,boolean firstCorrectUnassisted,
                             boolean hinted,boolean demonstrated,int replayCount,long activeMs) {
    public ItemOutcomeVO {
        Objects.requireNonNull(itemId);Objects.requireNonNull(outcome);
        if(replayCount<0 || activeMs<0 || firstCorrectUnassisted && !firstSubmitted)throw new IllegalArgumentException("Invalid derived item result");
    }
}
