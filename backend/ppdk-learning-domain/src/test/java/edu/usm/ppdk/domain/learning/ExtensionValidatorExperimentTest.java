package edu.usm.ppdk.domain.learning;

import edu.usm.ppdk.domain.curriculum.model.aggregate.ActivityVersionAggregate;
import edu.usm.ppdk.domain.curriculum.model.entity.*;
import edu.usm.ppdk.domain.curriculum.model.valobj.*;
import edu.usm.ppdk.domain.identity.model.valobj.*;
import edu.usm.ppdk.domain.learning.model.entity.*;
import edu.usm.ppdk.domain.learning.model.valobj.*;
import edu.usm.ppdk.domain.learning.service.impl.*;
import edu.usm.ppdk.domain.learning.service.IItemEvidenceValidator;
import edu.usm.ppdk.types.common.ContextId;
import edu.usm.ppdk.types.exception.BusinessException;
import org.junit.jupiter.api.Test;
import java.time.Instant;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

/** 仅测试的第三策略：schema1/payload2先重听再确认；生产注册/协议不变。 */
class ExtensionValidatorExperimentTest {
    final SupportSettingsVO settings=new SupportSettingsVO(3,false,false,RewardKindVO.STAR);
    final Instant now=Instant.parse("2026-10-16T00:00:00.000Z");
    final ActivityVersionAggregate activity=activity("c2");
    final IItemEvidenceValidator experiment=new ListenConfirmValidator();
    final EvidenceValidatorRegistry registry=new EvidenceValidatorRegistry(List.of(new SelectOneEvidenceValidator(),new OrderStepsEvidenceValidator(),experiment));
    final EvidenceValidationServiceImpl service=new EvidenceValidationServiceImpl(registry);
    @Test void oneRegistrationSelectsThirdExactFormatAndKeepsTwoOriginals() {
        assertSame(experiment,registry.forType("SELECT_ONE",1,2));
        assertInstanceOf(SelectOneEvidenceValidator.class,registry.forType("SELECT_ONE",1,1));
        assertInstanceOf(OrderStepsEvidenceValidator.class,registry.forType("ORDER_STEPS",1,1));
        invalid("format",()->registry.forType("SELECT_ONE",1,3));
        invalid("format",()->registry.forType("EXPERIMENTAL_ENGINE",1,2));
        assertThrows(IllegalArgumentException.class,()->new EvidenceValidatorRegistry(List.of(experiment,new ListenConfirmValidator())));
    }
    @Test void newRuleUsesUnchangedWholeAttemptCountsStateAndReward() {
        var result=validate(EndReasonVO.FINISHED,List.of(confirm(1),confirm(2),confirm(3)));
        assertEquals(new CountsVO(3,3,3,3,0,0,0,0,0,3),result.counts());
        assertEquals(AttemptStateVO.COMPLETED,result.state());assertEquals(RewardKindVO.STAR,result.rewardKind());
        assertEquals(List.of(OutcomeKindVO.CORRECT_FIRST,OutcomeKindVO.CORRECT_FIRST,OutcomeKindVO.CORRECT_FIRST),result.items().stream().map(ItemOutcomeVO::outcome).toList());
    }
    @Test void thirdRuleRejectsMissingReplayWrongChoiceAndExtraEvents() {
        for(var item:List.of(item(1,answer(1,"c2")),item(1,event(1,EvidenceKindVO.REPLAY),answer(2,"c1")),item(1,event(1,EvidenceKindVO.REPLAY),answer(2,"c2"),event(3,EvidenceKindVO.REPLAY))))
            invalid("items[item1]",()->validate(EndReasonVO.FINISHED,List.of(item,confirm(2),confirm(3))));
    }
    @Test void genericStoppedAndSkipRulesWorkWithoutEngineBranches() {
        var early=validate(EndReasonVO.STOPPED,List.of(item(1,event(1,EvidenceKindVO.REPLAY)),unopened(2),unopened(3)));
        assertEquals(new CountsVO(3,0,0,0,0,0,0,2,1,1),early.counts());assertEquals(AttemptStateVO.ENDED_EARLY,early.state());assertNull(early.rewardKind());
        var skipped=validate(EndReasonVO.FINISHED,List.of(item(1,event(1,EvidenceKindVO.REPLAY),event(2,EvidenceKindVO.SKIP)),confirm(2),confirm(3)));
        assertEquals(new CountsVO(3,2,2,2,0,0,1,0,0,3),skipped.counts());assertEquals(AttemptStateVO.FINISHED_WITH_SKIPS,skipped.state());assertNull(skipped.rewardKind());
        invalid("items[item2]",()->validate(EndReasonVO.STOPPED,List.of(item(1,event(1,EvidenceKindVO.REPLAY)),confirm(2),unopened(3))));
    }
    @Test void productionRegistrationStillRejectsExperimentalPayload() {
        var original=new EvidenceValidationServiceImpl(new EvidenceValidatorRegistry(List.of(new SelectOneEvidenceValidator(),new OrderStepsEvidenceValidator())));
        invalid("format",()->original.validate(activity,settings,envelope(EndReasonVO.FINISHED,List.of(confirm(1),confirm(2),confirm(3)))));
    }
    static final class ListenConfirmValidator implements IItemEvidenceValidator {
        public EvidenceFormatVO format(){return new EvidenceFormatVO("SELECT_ONE",1,2);}
        public ItemOutcomeVO replay(ActivityItemEntity authored,SupportSettingsVO settings,ItemEvidenceEntity evidence){
            var events=evidence.events();String path="items["+evidence.itemId()+"]";
            if(events.isEmpty()||events.size()>2||events.getFirst().kind()!=EvidenceKindVO.REPLAY)throw EvidenceRules.invalid(path,"Replay must precede confirmation");
            if(events.size()==1)return new ItemOutcomeVO(evidence.itemId(),OutcomeKindVO.UNFINISHED,false,false,false,false,1,evidence.activeMs());
            var terminal=events.get(1);
            if(terminal.kind()==EvidenceKindVO.SKIP)return new ItemOutcomeVO(evidence.itemId(),OutcomeKindVO.SKIPPED,false,false,false,false,1,evidence.activeMs());
            if(terminal.kind()!=EvidenceKindVO.ANSWER||!(terminal.answer() instanceof SelectAnswerVO answer)||!answer.selectedChoiceId().equals(((SelectItemEntity)authored).correctChoiceId()))throw EvidenceRules.invalid(path,"Confirmation must name the authored choice");
            return new ItemOutcomeVO(evidence.itemId(),OutcomeKindVO.CORRECT_FIRST,true,true,false,false,1,evidence.activeMs());
        }
    }
    private ItemEvidenceEntity confirm(int id){return item(id,event(1,EvidenceKindVO.REPLAY),answer(2,"c2"));}
    private void invalid(String path,Runnable action) {var error=assertThrows(BusinessException.class,action::run);assertEquals("INVALID_EVIDENCE",error.code());assertTrue(error.fieldErrors().keySet().stream().anyMatch(k->k.startsWith(path)),"Error must locate "+path);}
    private EvidenceEventVO answer(int seq,String id) {return new EvidenceEventVO(seq,EvidenceKindVO.ANSWER,new SelectAnswerVO(id));}
    private EvidenceEventVO event(int seq,EvidenceKindVO kind) {return new EvidenceEventVO(seq,kind,null);}
    private ItemEvidenceEntity item(int id,EvidenceEventVO... events) {return new ItemEvidenceEntity("item"+id,true,100,List.of(events));}
    private ItemEvidenceEntity unopened(int id) {return new ItemEvidenceEntity("item"+id,false,0,List.of());}
    private ValidatedAttemptVO validate(EndReasonVO reason,List<ItemEvidenceEntity> items) {return service.validate(activity,settings,envelope(reason,items));}
    private AttemptEnvelopeEntity envelope(EndReasonVO reason,List<ItemEvidenceEntity> items) {return new AttemptEnvelopeEntity(UUID.randomUUID(),new ContextId(UUID.randomUUID()),activity.key(),2,UUID.randomUUID(),now,now,items.stream().mapToLong(ItemEvidenceEntity::activeMs).sum(),reason,items);}
    private ActivityVersionAggregate activity(String correct) {
        String image="/content/unit-evidence/v1/image.svg",audio="/content/unit-evidence/v1/audio.wav",hash="0".repeat(64);
        var choices=List.of(new ActivityChoiceVO("c1","One",image,null),new ActivityChoiceVO("c2","Two",image,null),new ActivityChoiceVO("c3","Three",image,null));
        List<ActivityItemEntity> items=java.util.stream.IntStream.rangeClosed(1,3).mapToObj(i->(ActivityItemEntity)new SelectItemEntity("item"+i,"Choose two.",audio,choices,correct)).toList();
        return new ActivityVersionAggregate(new ActivityKeyVO("unit-evidence",1),"Evidence", "SELECT_ONE",1,"en",items,List.of(new ContentResourceVO(image,hash,1,"image/svg+xml"),new ContentResourceVO(audio,hash,1,"audio/wav")),hash);
    }
}
