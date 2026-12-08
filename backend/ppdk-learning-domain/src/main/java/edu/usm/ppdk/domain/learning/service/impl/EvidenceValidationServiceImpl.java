package edu.usm.ppdk.domain.learning.service.impl;
import edu.usm.ppdk.domain.curriculum.model.aggregate.ActivityVersionAggregate;
import edu.usm.ppdk.domain.identity.model.valobj.SupportSettingsVO;
import edu.usm.ppdk.domain.learning.model.entity.AttemptEnvelopeEntity;
import edu.usm.ppdk.domain.learning.model.valobj.*;
import edu.usm.ppdk.domain.learning.service.IEvidenceValidationService;
import java.util.*;

public final class EvidenceValidationServiceImpl implements IEvidenceValidationService {
    private final EvidenceValidatorRegistry registry;
    public EvidenceValidationServiceImpl(EvidenceValidatorRegistry registry) {this.registry=registry;}
    public ValidatedAttemptVO validate(ActivityVersionAggregate activity,SupportSettingsVO settings,AttemptEnvelopeEntity evidence) {
        Objects.requireNonNull(activity);Objects.requireNonNull(settings);Objects.requireNonNull(evidence);
        if(!activity.key().equals(evidence.activity()))throw EvidenceRules.invalid("activityId","Evidence does not match the supplied frozen activity version");
        var validator=registry.forType(activity.type(),activity.schemaVersion(),evidence.payloadVersion());
        if(activity.itemCount()!=evidence.items().size())throw EvidenceRules.invalid("items","Every authored item must occur exactly once");
        var outcomes=new ArrayList<ItemOutcomeVO>();boolean unopened=false,unfinished=false;long total=0;
        for(int index=0;index<activity.itemCount();index++) {
            var authored=activity.items().get(index);var item=evidence.items().get(index);String path="items["+item.itemId()+"]";
            if(!authored.id().equals(item.itemId()))throw EvidenceRules.invalid("items["+index+"].itemId","Items must match the complete authored order without duplicates");
            total+=item.activeMs();
            if(!item.visited()) {
                if(!item.events().isEmpty() || item.activeMs()!=0)throw EvidenceRules.invalid(path,"Unopened items require empty events and zero active duration");
                unopened=true;outcomes.add(new ItemOutcomeVO(item.itemId(),OutcomeKindVO.UNATTEMPTED,false,false,false,false,0,0));continue;
            }
            if(unopened || unfinished)throw EvidenceRules.invalid(path,"Visited items must be a prefix and cannot follow an unfinished item");
            for(int eventIndex=0;eventIndex<item.events().size();eventIndex++) {
                var event=item.events().get(eventIndex);
                if(event.seq()!=eventIndex+1)throw EvidenceRules.invalid(path+".events[seq="+event.seq()+"]","Event sequence must start at one and remain contiguous");
            }
            var outcome=validator.replay(authored,settings,item);outcomes.add(outcome);unfinished=!outcome.outcome().terminal();
        }
        if(total!=evidence.activeMs())throw EvidenceRules.invalid("activeMs","Attempt active duration must equal the sum of item durations");
        boolean allTerminal=outcomes.stream().allMatch(i->i.outcome().terminal());
        if((evidence.endReason()==EndReasonVO.FINISHED)!=allTerminal)throw EvidenceRules.invalid("endReason","FINISHED requires every item terminal; STOPPED requires an unfinished or unopened item");
        var counts=CountsVO.from(outcomes);
        var state=!allTerminal?AttemptStateVO.ENDED_EARLY:counts.skippedItems()>0?AttemptStateVO.FINISHED_WITH_SKIPS:AttemptStateVO.COMPLETED;
        return new ValidatedAttemptVO(evidence,outcomes,counts,state,state==AttemptStateVO.COMPLETED?settings.rewardKind():null);
    }
}
