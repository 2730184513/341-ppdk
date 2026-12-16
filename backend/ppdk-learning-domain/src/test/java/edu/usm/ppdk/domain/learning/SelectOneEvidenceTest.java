package edu.usm.ppdk.domain.learning;

import edu.usm.ppdk.domain.curriculum.model.aggregate.ActivityVersionAggregate;
import edu.usm.ppdk.domain.curriculum.model.entity.*;
import edu.usm.ppdk.domain.curriculum.model.valobj.*;
import edu.usm.ppdk.domain.identity.model.valobj.*;
import edu.usm.ppdk.domain.learning.model.entity.*;
import edu.usm.ppdk.domain.learning.model.valobj.*;
import edu.usm.ppdk.domain.learning.service.impl.*;
import edu.usm.ppdk.types.common.ContextId;
import edu.usm.ppdk.types.exception.BusinessException;
import org.junit.jupiter.api.Test;
import java.time.Instant;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class SelectOneEvidenceTest {
    final EvidenceValidationServiceImpl service=new EvidenceValidationServiceImpl(new EvidenceValidatorRegistry(List.of(new SelectOneEvidenceValidator())));
    final SupportSettingsVO settings=new SupportSettingsVO(3,false,false,RewardKindVO.LEAF);
    final Instant now=Instant.parse("2026-10-16T00:00:00.000Z");
    final ActivityVersionAggregate activity=activity("c2");
    @Test void firstRetryAndHintProduceIndependentCountsAndRewardEligibility() {
        var result=validate(EndReasonVO.FINISHED,List.of(item(1,answer(1,"c2")),item(2,answer(1,"c1"),answer(2,"c2")),item(3,event(1,EvidenceKindVO.HINT_REVEALED),answer(2,"c2"))));
        assertEquals(List.of(OutcomeKindVO.CORRECT_FIRST,OutcomeKindVO.CORRECT_AFTER_RETRY,OutcomeKindVO.CORRECT_WITH_HINT),result.items().stream().map(ItemOutcomeVO::outcome).toList());
        assertEquals(new CountsVO(3,3,1,3,1,0,0,0,0,0),result.counts());assertEquals(AttemptStateVO.COMPLETED,result.state());assertEquals(RewardKindVO.LEAF,result.rewardKind());
        assertFalse(result.items().get(2).firstCorrectUnassisted());
    }
    @Test void hintAfterWrongHasPriorityOverRetryAndReplayDoesNotPenalizeFirst() {
        var result=validate(EndReasonVO.FINISHED,List.of(item(1,event(1,EvidenceKindVO.REPLAY),answer(2,"c2")),item(2,answer(1,"c1"),event(2,EvidenceKindVO.HINT_REVEALED),event(3,EvidenceKindVO.REPLAY),answer(4,"c2")),item(3,answer(1,"c2"))));
        assertEquals(new CountsVO(3,3,2,3,1,0,0,0,0,2),result.counts());assertEquals(OutcomeKindVO.CORRECT_WITH_HINT,result.items().get(1).outcome());
    }
    @Test void skipRetainsHelpAndFirstSubmissionFactsWithoutReward() {
        var result=validate(EndReasonVO.FINISHED,List.of(item(1,answer(1,"c1"),event(2,EvidenceKindVO.HINT_REVEALED),event(3,EvidenceKindVO.SKIP)),item(2,event(1,EvidenceKindVO.HINT_REVEALED),event(2,EvidenceKindVO.SKIP)),item(3,answer(1,"c2"))));
        assertEquals(new CountsVO(3,2,1,1,2,0,2,0,0,0),result.counts());assertEquals(AttemptStateVO.FINISHED_WITH_SKIPS,result.state());assertNull(result.rewardKind());
    }
    @Test void stoppedOpenItemAndUnopenedSuffixHaveDistinctResults() {
        var result=validate(EndReasonVO.STOPPED,List.of(item(1,answer(1,"c1")),unopened(2),unopened(3)));
        assertEquals(List.of(OutcomeKindVO.UNFINISHED,OutcomeKindVO.UNATTEMPTED,OutcomeKindVO.UNATTEMPTED),result.items().stream().map(ItemOutcomeVO::outcome).toList());
        assertEquals(new CountsVO(3,1,0,0,0,0,0,2,1,0),result.counts());assertEquals(AttemptStateVO.ENDED_EARLY,result.state());assertNull(result.rewardKind());
    }
    @Test void immediateStopAndOpenedWithoutEventsAreBothLegal() {
        assertEquals(new CountsVO(3,0,0,0,0,0,0,3,0,0),validate(EndReasonVO.STOPPED,List.of(unopened(1),unopened(2),unopened(3))).counts());
        var opened=new ItemEvidenceEntity("item1",true,0,List.of());
        assertEquals(new CountsVO(3,0,0,0,0,0,0,2,1,0),validate(EndReasonVO.STOPPED,List.of(opened,unopened(2),unopened(3))).counts());
    }
    @Test void stoppedBetweenTerminalAndNextOpenIsLegalButAllTerminalStoppedIsNot() {
        assertEquals(new CountsVO(3,1,1,1,0,0,0,2,0,0),validate(EndReasonVO.STOPPED,List.of(item(1,answer(1,"c2")),unopened(2),unopened(3))).counts());
        invalid("endReason",()->validate(EndReasonVO.STOPPED,completed()));
        invalid("endReason",()->validate(EndReasonVO.FINISHED,List.of(item(1,answer(1,"c1")),unopened(2),unopened(3))));
    }
    @Test void everyEventAfterCorrectOrSkipIsRejectedIncludingReplay() {
        for(var kind:EvidenceKindVO.values())for(var terminal:List.of(answer(1,"c2"),event(1,EvidenceKindVO.SKIP))) {
            var after=kind==EvidenceKindVO.ANSWER?answer(2,"c2"):event(2,kind);
            invalid("items[item1].events[seq=2]",()->validate(EndReasonVO.FINISHED,List.of(item(1,terminal,after),item(2,answer(1,"c2")),item(3,answer(1,"c2")))));
        }
    }
    @Test void seqStartsAtOneWithoutGapsDuplicatesOrNegativeValues() {
        for(int seq:List.of(-1,0,2,10))invalid("items[item1].events[seq="+seq+"]",()->validate(EndReasonVO.FINISHED,List.of(item(1,answer(seq,"c2")),item(2,answer(1,"c2")),item(3,answer(1,"c2")))));
        invalid("items[item1].events[seq=1]",()->validate(EndReasonVO.FINISHED,List.of(item(1,event(1,EvidenceKindVO.REPLAY),answer(1,"c2")),item(2,answer(1,"c2")),item(3,answer(1,"c2")))));
    }
    @Test void authoredItemsMustOccurOnceInExactOrder() {
        invalid("items",()->validate(EndReasonVO.FINISHED,completed().subList(0,2)));
        invalid("items[1].itemId",()->validate(EndReasonVO.FINISHED,List.of(item(1,answer(1,"c2")),item(1,answer(1,"c2")),item(3,answer(1,"c2")))));
        invalid("items[0].itemId",()->validate(EndReasonVO.FINISHED,List.of(item(2,answer(1,"c2")),item(1,answer(1,"c2")),item(3,answer(1,"c2")))));
    }
    @Test void unfinishedAndUnopenedCannotPrecedeVisitedItems() {
        invalid("items[item2]",()->validate(EndReasonVO.STOPPED,List.of(item(1,answer(1,"c1")),item(2,answer(1,"c2")),unopened(3))));
        invalid("items[item2]",()->validate(EndReasonVO.STOPPED,List.of(unopened(1),item(2,answer(1,"c2")),unopened(3))));
        invalid("items[item1]",()->validate(EndReasonVO.STOPPED,List.of(new ItemEvidenceEntity("item1",false,1,List.of()),unopened(2),unopened(3))));
        invalid("items[item1]",()->validate(EndReasonVO.STOPPED,List.of(new ItemEvidenceEntity("item1",false,0,List.of(event(1,EvidenceKindVO.REPLAY))),unopened(2),unopened(3))));
    }
    @Test void hiddenChoiceIsRejectedWithTwoOptionsButCorrectAndFirstDistractorRemain() {
        var two=new SupportSettingsVO(2,false,false,RewardKindVO.STAR);
        var valid=List.of(item(1,answer(1,"c1"),answer(2,"c2")),item(2,answer(1,"c2")),item(3,answer(1,"c2")));
        assertEquals(RewardKindVO.STAR,service.validate(activity,two,envelope(EndReasonVO.FINISHED,valid)).rewardKind());
        var hidden=List.of(item(1,answer(1,"c3"),answer(2,"c2")),item(2,answer(1,"c2")),item(3,answer(1,"c2")));
        invalid("items[item1].events[seq=1].answer.selectedChoiceId",()->service.validate(activity,two,envelope(EndReasonVO.FINISHED,hidden)));
        assertEquals(OutcomeKindVO.CORRECT_AFTER_RETRY,service.validate(activity,settings,envelope(EndReasonVO.FINISHED,hidden)).items().getFirst().outcome());
    }
    @Test void answerTypeDemoAndRepeatedHintAreRejected() {
        var wrongType=new EvidenceEventVO(1,EvidenceKindVO.ANSWER,new OrderAnswerVO(List.of("a","b","c")));
        for(var wrong:List.of(wrongType,event(1,EvidenceKindVO.DEMO_REVEALED),event(1,EvidenceKindVO.DEMO_COMPLETED)))invalid("items[item1].events[seq=1]",()->validate(EndReasonVO.STOPPED,List.of(item(1,wrong),unopened(2),unopened(3))));
        invalid("items[item1].events[seq=2]",()->validate(EndReasonVO.STOPPED,List.of(item(1,event(1,EvidenceKindVO.HINT_REVEALED),event(2,EvidenceKindVO.HINT_REVEALED)),unopened(2),unopened(3))));
        invalid("events[seq=1]",()->new EvidenceEventVO(1,EvidenceKindVO.REPLAY,new SelectAnswerVO("c1")));
        invalid("events[seq=1]",()->new EvidenceEventVO(1,EvidenceKindVO.ANSWER,null));
    }
    @Test void durationUsesExactSumAndDoesNotTrustWallClock() {
        var value=envelope(EndReasonVO.FINISHED,completed());
        var reversed=new AttemptEnvelopeEntity(value.attemptId(),value.contextId(),value.activity(),1,value.deviceId(),now,now.minusSeconds(99),value.activeMs(),value.endReason(),value.items());
        assertEquals(AttemptStateVO.COMPLETED,service.validate(activity,settings,reversed).state());
        var wrongTotal=new AttemptEnvelopeEntity(value.attemptId(),value.contextId(),value.activity(),1,value.deviceId(),now,now,1,value.endReason(),value.items());
        invalid("activeMs",()->service.validate(activity,settings,wrongTotal));
        invalid("items[item1].activeMs",()->new ItemEvidenceEntity("item1",true,-1,List.of()));
        invalid("items[item1].activeMs",()->new ItemEvidenceEntity("item1",true,86_400_001,List.of()));
        var atLimit=List.of(new ItemEvidenceEntity("item1",true,86_400_000,List.of(answer(1,"c2"))),new ItemEvidenceEntity("item2",true,0,List.of(answer(1,"c2"))),new ItemEvidenceEntity("item3",true,0,List.of(answer(1,"c2"))));
        assertEquals(86_400_000,validate(EndReasonVO.FINISHED,atLimit).evidence().activeMs());
        invalid("startedAt",()->new AttemptEnvelopeEntity(value.attemptId(),value.contextId(),value.activity(),1,value.deviceId(),now.plusNanos(1),now,0,value.endReason(),value.items()));
    }
    @Test void eventLimitIsInclusiveAndDefensiveCopiesPreventMutation() {
        var events=new ArrayList<EvidenceEventVO>();for(int i=1;i<=2000;i++)events.add(event(i,EvidenceKindVO.REPLAY));
        var evidence=new ItemEvidenceEntity("item1",true,0,events);events.clear();assertEquals(2000,evidence.events().size());
        var result=validate(EndReasonVO.STOPPED,List.of(evidence,unopened(2),unopened(3)));assertEquals(2000,result.counts().replayCount());
        assertThrows(UnsupportedOperationException.class,()->evidence.events().clear());assertThrows(UnsupportedOperationException.class,()->result.items().clear());
        events.addAll(evidence.events());events.add(event(2001,EvidenceKindVO.REPLAY));invalid("items[item1].events",()->new ItemEvidenceEntity("item1",true,0,events));
        var inputs=new ArrayList<>(completed());var envelope=envelope(EndReasonVO.FINISHED,inputs);inputs.clear();assertEquals(3,envelope.items().size());
    }
    @Test void identifiersNormalizeNfcButNeverTrimOrIgnoreCase() {
        assertEquals("café",new SelectAnswerVO("cafe\u0301").selectedChoiceId());assertEquals(" c2 ",new SelectAnswerVO(" c2 ").selectedChoiceId());
        for(String choice:List.of("C2"," c2 ","unknown"))invalid("items[item1].events[seq=1].answer.selectedChoiceId",()->validate(EndReasonVO.STOPPED,List.of(item(1,answer(1,choice)),unopened(2),unopened(3))));
        invalid("answer.selectedChoiceId",()->new SelectAnswerVO("\ud800"));
    }
    @Test void exactFormatRegistryRejectsUnknownVersionsAndDuplicateRegistration() {
        var registry=new EvidenceValidatorRegistry(List.of(new SelectOneEvidenceValidator()));
        invalid("format",()->registry.forType("ORDER_STEPS",1,1));invalid("format",()->registry.forType("SELECT_ONE",2,1));invalid("format",()->registry.forType("SELECT_ONE",1,2));
        assertThrows(IllegalArgumentException.class,()->new EvidenceValidatorRegistry(List.of(new SelectOneEvidenceValidator(),new SelectOneEvidenceValidator())));
        var value=envelope(EndReasonVO.FINISHED,completed());
        invalid("format",()->service.validate(activity,settings,new AttemptEnvelopeEntity(value.attemptId(),value.contextId(),value.activity(),2,value.deviceId(),now,now,value.activeMs(),value.endReason(),value.items())));
    }
    private void invalid(String path,Runnable action) {var error=assertThrows(BusinessException.class,action::run);assertEquals("INVALID_EVIDENCE",error.code());assertTrue(error.fieldErrors().keySet().stream().anyMatch(k->k.startsWith(path)),"Error must locate "+path);}
    private EvidenceEventVO answer(int seq,String id) {return new EvidenceEventVO(seq,EvidenceKindVO.ANSWER,new SelectAnswerVO(id));}
    private EvidenceEventVO event(int seq,EvidenceKindVO kind) {return new EvidenceEventVO(seq,kind,null);}
    private ItemEvidenceEntity item(int id,EvidenceEventVO... events) {return new ItemEvidenceEntity("item"+id,true,100,List.of(events));}
    private ItemEvidenceEntity unopened(int id) {return new ItemEvidenceEntity("item"+id,false,0,List.of());}
    private List<ItemEvidenceEntity> completed() {return List.of(item(1,answer(1,"c2")),item(2,answer(1,"c2")),item(3,answer(1,"c2")));}
    private ValidatedAttemptVO validate(EndReasonVO reason,List<ItemEvidenceEntity> items) {return service.validate(activity,settings,envelope(reason,items));}
    private AttemptEnvelopeEntity envelope(EndReasonVO reason,List<ItemEvidenceEntity> items) {return new AttemptEnvelopeEntity(UUID.randomUUID(),new ContextId(UUID.randomUUID()),activity.key(),1,UUID.randomUUID(),now,now,items.stream().mapToLong(ItemEvidenceEntity::activeMs).sum(),reason,items);}
    private ActivityVersionAggregate activity(String correct) {
        String image="/content/unit-evidence/v1/image.svg",audio="/content/unit-evidence/v1/audio.wav",hash="0".repeat(64);
        var choices=List.of(new ActivityChoiceVO("c1","One",image,null),new ActivityChoiceVO("c2","Two",image,null),new ActivityChoiceVO("c3","Three",image,null));
        List<ActivityItemEntity> items=java.util.stream.IntStream.rangeClosed(1,3).mapToObj(i->(ActivityItemEntity)new SelectItemEntity("item"+i,"Choose two.",audio,choices,correct)).toList();
        return new ActivityVersionAggregate(new ActivityKeyVO("unit-evidence",1),"Evidence", "SELECT_ONE",1,"en",items,List.of(new ContentResourceVO(image,hash,1,"image/svg+xml"),new ContentResourceVO(audio,hash,1,"audio/wav")),hash);
    }
}
