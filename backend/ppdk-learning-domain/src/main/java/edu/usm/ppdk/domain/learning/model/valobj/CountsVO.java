package edu.usm.ppdk.domain.learning.model.valobj;
import java.util.List;
/** Help exposure may overlap with skips or interruptions. Tally outcome categories and first-attempt denominators separately. */
public record CountsVO(long plannedItems,long firstSubmitted,long firstCorrectUnassisted,long resolvedItems,long hintedItems,
                       long demonstratedItems,long skippedItems,long unattemptedItems,long unfinishedItems,long replayCount) {
    public CountsVO {
        long[] values={plannedItems,firstSubmitted,firstCorrectUnassisted,resolvedItems,hintedItems,demonstratedItems,skippedItems,unattemptedItems,unfinishedItems,replayCount};
        for(long value:values)if(value<0)throw new IllegalArgumentException("Negative derived count");
        if(firstSubmitted>plannedItems || firstCorrectUnassisted>firstSubmitted || firstCorrectUnassisted>resolvedItems || hintedItems>plannedItems || demonstratedItems>plannedItems
                || resolvedItems+skippedItems+unattemptedItems+unfinishedItems!=plannedItems)throw new IllegalArgumentException("Inconsistent derived counts");
    }
    public static CountsVO from(List<ItemOutcomeVO> items) {
        long submitted=0,first=0,resolved=0,hinted=0,demo=0,skipped=0,unattempted=0,unfinished=0,replays=0;
        for(var i:items) {
            if(i.firstSubmitted())submitted++;if(i.firstCorrectUnassisted())first++;if(i.outcome().resolved())resolved++;
            if(i.hinted())hinted++;if(i.demonstrated())demo++;replays+=i.replayCount();
            switch(i.outcome()){case SKIPPED->skipped++;case UNATTEMPTED->unattempted++;case UNFINISHED->unfinished++;default->{}}
        }
        return new CountsVO(items.size(),submitted,first,resolved,hinted,demo,skipped,unattempted,unfinished,replays);
    }
}
