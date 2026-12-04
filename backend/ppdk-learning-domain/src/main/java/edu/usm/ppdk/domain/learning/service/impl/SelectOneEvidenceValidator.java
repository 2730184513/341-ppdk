package edu.usm.ppdk.domain.learning.service.impl;
import edu.usm.ppdk.domain.curriculum.model.entity.*;
import edu.usm.ppdk.domain.identity.model.valobj.SupportSettingsVO;
import edu.usm.ppdk.domain.learning.model.entity.ItemEvidenceEntity;
import edu.usm.ppdk.domain.learning.model.valobj.*;
import edu.usm.ppdk.domain.learning.service.IItemEvidenceValidator;

/** Reject events after the terminal state. A hint records help exposure, and a correct outcome takes priority over retry classification. */
public final class SelectOneEvidenceValidator implements IItemEvidenceValidator {
    public EvidenceFormatVO format() {return new EvidenceFormatVO("SELECT_ONE",1,1);}
    public ItemOutcomeVO replay(ActivityItemEntity authored,SupportSettingsVO settings,ItemEvidenceEntity evidence) {
        if(!(authored instanceof SelectItemEntity item))throw new IllegalArgumentException("SELECT_ONE validator requires select content");
        var choices=item.executableChoices(settings.optionCount()).stream().map(c->c.id()).toList();
        boolean submitted=false,firstCorrect=false,hinted=false;int replays=0;OutcomeKindVO outcome=null;
        for(var event:evidence.events()) {
            String path="items["+item.id()+"].events[seq="+event.seq()+"]";
            if(outcome!=null)throw EvidenceRules.invalid(path,"No event is allowed after an item reaches a terminal outcome");
            switch(event.kind()) {
                case REPLAY->replays++;
                case HINT_REVEALED->{if(hinted)throw EvidenceRules.invalid(path,"Hint may be revealed only once");hinted=true;}
                case SKIP->outcome=OutcomeKindVO.SKIPPED;
                case ANSWER->{
                    if(!(event.answer() instanceof SelectAnswerVO answer))throw EvidenceRules.invalid(path+".answer","Answer type does not match SELECT_ONE");
                    if(!choices.contains(answer.selectedChoiceId()))throw EvidenceRules.invalid(path+".answer.selectedChoiceId","Answer must use an effective authored choice");
                    boolean first=!submitted;submitted=true;
                    if(answer.selectedChoiceId().equals(item.correctChoiceId())) {
                        firstCorrect=first && !hinted;
                        outcome=hinted?OutcomeKindVO.CORRECT_WITH_HINT:first?OutcomeKindVO.CORRECT_FIRST:OutcomeKindVO.CORRECT_AFTER_RETRY;
                    }
                }
                case DEMO_REVEALED,DEMO_COMPLETED->throw EvidenceRules.invalid(path,"Demonstration events are not supported by SELECT_ONE");
            }
        }
        return new ItemOutcomeVO(item.id(),outcome==null?OutcomeKindVO.UNFINISHED:outcome,submitted,firstCorrect,hinted,false,replays,evidence.activeMs());
    }
}
