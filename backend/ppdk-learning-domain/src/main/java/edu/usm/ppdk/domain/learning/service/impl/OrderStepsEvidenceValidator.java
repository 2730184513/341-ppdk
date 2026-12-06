package edu.usm.ppdk.domain.learning.service.impl;

import edu.usm.ppdk.domain.curriculum.model.entity.*;
import edu.usm.ppdk.domain.identity.model.valobj.SupportSettingsVO;
import edu.usm.ppdk.domain.learning.model.entity.ItemEvidenceEntity;
import edu.usm.ppdk.domain.learning.model.valobj.*;
import edu.usm.ppdk.domain.learning.service.IItemEvidenceValidator;
import java.util.HashSet;

/** Three-card checks and demonstrations are distinct evidence. After showing the demonstration, reject a new independent answer. */
public final class OrderStepsEvidenceValidator implements IItemEvidenceValidator {
    public EvidenceFormatVO format() {return new EvidenceFormatVO("ORDER_STEPS",1,1);}
    public ItemOutcomeVO replay(ActivityItemEntity authored,SupportSettingsVO settings,ItemEvidenceEntity evidence) {
        if(!(authored instanceof OrderItemEntity item))throw new IllegalArgumentException("ORDER_STEPS validator requires order content");
        var cards=new HashSet<>(item.cards().stream().map(c->c.id()).toList());
        boolean submitted=false,firstCorrect=false,demonstrated=false;int replays=0;OutcomeKindVO outcome=null;
        for(var event:evidence.events()) {
            String path="items["+item.id()+"].events[seq="+event.seq()+"]";
            if(outcome!=null)throw EvidenceRules.invalid(path,"No event is allowed after an item reaches a terminal outcome");
            switch(event.kind()) {
                case REPLAY->replays++;
                case SKIP->outcome=OutcomeKindVO.SKIPPED;
                case HINT_REVEALED->throw EvidenceRules.invalid(path,"Hints are not supported by ORDER_STEPS");
                case DEMO_REVEALED->{if(demonstrated)throw EvidenceRules.invalid(path,"Demonstration may be revealed only once");demonstrated=true;}
                case DEMO_COMPLETED->{if(!demonstrated)throw EvidenceRules.invalid(path,"Demonstration must be revealed before completion");outcome=OutcomeKindVO.ASSISTED_DEMO;}
                case ANSWER->{
                    if(demonstrated)throw EvidenceRules.invalid(path,"No answer is allowed after demonstration disclosure");
                    if(!(event.answer() instanceof OrderAnswerVO answer))throw EvidenceRules.invalid(path+".answer","Answer type does not match ORDER_STEPS");
                    if(!cards.equals(new HashSet<>(answer.orderedCardIds())))throw EvidenceRules.invalid(path+".answer.orderedCardIds","Answer must be a permutation of all three authored cards");
                    boolean first=!submitted;submitted=true;
                    if(answer.orderedCardIds().equals(item.correctOrder())) {firstCorrect=first;outcome=first?OutcomeKindVO.CORRECT_FIRST:OutcomeKindVO.CORRECT_AFTER_RETRY;}
                }
            }
        }
        return new ItemOutcomeVO(item.id(),outcome==null?OutcomeKindVO.UNFINISHED:outcome,submitted,firstCorrect,false,demonstrated,replays,evidence.activeMs());
    }
}
