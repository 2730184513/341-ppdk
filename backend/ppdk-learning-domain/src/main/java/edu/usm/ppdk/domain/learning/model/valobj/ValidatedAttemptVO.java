package edu.usm.ppdk.domain.learning.model.valobj;
import edu.usm.ppdk.domain.identity.model.valobj.RewardKindVO;
import edu.usm.ppdk.domain.learning.model.entity.AttemptEnvelopeEntity;
import java.util.List;
import java.util.Objects;
/** Eligibility describes a potential reward. The subsequent case transaction persists the reward and the first receipt. */
public record ValidatedAttemptVO(AttemptEnvelopeEntity evidence,List<ItemOutcomeVO> items,CountsVO counts,AttemptStateVO state,RewardKindVO rewardKind) {
    public ValidatedAttemptVO {
        Objects.requireNonNull(evidence);Objects.requireNonNull(counts);Objects.requireNonNull(state);items=List.copyOf(items);
        if(!counts.equals(CountsVO.from(items)) || (state==AttemptStateVO.COMPLETED)!=(rewardKind!=null))throw new IllegalArgumentException("Inconsistent validated attempt");
    }
}
