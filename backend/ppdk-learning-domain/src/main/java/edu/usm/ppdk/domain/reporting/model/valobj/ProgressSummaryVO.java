package edu.usm.ppdk.domain.reporting.model.valobj;
import edu.usm.ppdk.domain.learning.model.valobj.CountsVO;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.Objects;

/** 统计只使用整数累计值，不平均每次练习的百分比。 */
public record ProgressSummaryVO(CountsVO counts,long completedCount,long finishedWithSkipsCount,long endedEarlyCount,long rewardCount,Instant latestReceivedAt) {
    public ProgressSummaryVO {
        Objects.requireNonNull(counts);
        if(completedCount<0 || finishedWithSkipsCount<0 || endedEarlyCount<0 || rewardCount<0)throw new IllegalArgumentException("Negative report count");
    }
    public BigDecimal completionRate(){return ratio(completedCount,Math.addExact(Math.addExact(completedCount,finishedWithSkipsCount),endedEarlyCount));}
    public BigDecimal firstCorrectRate(){return ratio(counts.firstCorrectUnassisted(),counts.firstSubmitted());}
    public BigDecimal responseCoverage(){return ratio(counts.firstSubmitted(),counts.plannedItems());}
    public BigDecimal resolutionRate(){return ratio(counts.resolvedItems(),counts.plannedItems());}
    private static BigDecimal ratio(long numerator,long denominator) {
        return denominator==0?null:BigDecimal.valueOf(numerator).divide(BigDecimal.valueOf(denominator),6,RoundingMode.HALF_UP);
    }
}
