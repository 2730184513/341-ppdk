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

class OrderStepsEvidenceTest {
    final EvidenceValidationServiceImpl service=new EvidenceValidationServiceImpl(new EvidenceValidatorRegistry(List.of(new SelectOneEvidenceValidator(),new OrderStepsEvidenceValidator())));
    final SupportSettingsVO settings=new SupportSettingsVO(2,false,false,RewardKindVO.LEAF);
    final Instant now=Instant.parse("2026-10-16T00:00:00.000Z");
    final List<String> correct=List.of("c2","c1","c3"),wrong=List.of("c1","c2","c3");
    final ActivityVersionAggregate activity=activity(correct);

    @Test void firstRetryAndDemoHaveIndependentDenominatorsAndFrozenRewardEligibility() {
        var result=validate(EndReasonVO.FINISHED,List.of(item(1,answer(1,correct)),item(2,answer(1,wrong),answer(2,correct)),item(3,event(1,EvidenceKindVO.DEMO_REVEALED),event(2,EvidenceKindVO.REPLAY),event(3,EvidenceKindVO.DEMO_COMPLETED))));
        assertEquals(List.of(OutcomeKindVO.CORRECT_FIRST,OutcomeKindVO.CORRECT_AFTER_RETRY,OutcomeKindVO.ASSISTED_DEMO),result.items().stream().map(ItemOutcomeVO::outcome).toList());
        assertEquals(new CountsVO(3,2,1,3,0,1,0,0,0,1),result.counts());assertEquals(AttemptStateVO.COMPLETED,result.state());assertEquals(RewardKindVO.LEAF,result.rewardKind());
    }
    @Test void everyPermutationIsLegalButOnlyExactCorrectOrderResolves() {
        for(var order:List.of(List.of("c1","c2","c3"),List.of("c1","c3","c2"),List.of("c2","c1","c3"),List.of("c2","c3","c1"),List.of("c3","c1","c2"),List.of("c3","c2","c1"))) {
            var result=validate(order.equals(correct)?EndReasonVO.FINISHED:EndReasonVO.STOPPED,order.equals(correct)?List.of(item(1,answer(1,order)),item(2,answer(1,correct)),item(3,answer(1,correct))):List.of(item(1,answer(1,order)),unopened(2),unopened(3)));
            assertEquals(order.equals(correct)?OutcomeKindVO.CORRECT_FIRST:OutcomeKindVO.UNFINISHED,result.items().getFirst().outcome());assertTrue(result.items().getFirst().firstSubmitted());
        }
    }
    @Test void wrongBeforeDemoRetainsSubmissionButNeverIndependentCorrectness() {
        var result=validate(EndReasonVO.FINISHED,List.of(item(1,answer(1,wrong),event(2,EvidenceKindVO.DEMO_REVEALED),event(3,EvidenceKindVO.REPLAY),event(4,EvidenceKindVO.REPLAY),event(5,EvidenceKindVO.DEMO_COMPLETED)),item(2,answer(1,correct)),item(3,answer(1,correct))));
        assertEquals(new CountsVO(3,3,2,3,0,1,0,0,0,2),result.counts());assertFalse(result.items().getFirst().firstCorrectUnassisted());assertEquals(OutcomeKindVO.ASSISTED_DEMO,result.items().getFirst().outcome());
    }
    @Test void disclosureWithoutCompletionCanStopOrSkipAndDoesNotResolve() {
        var stopped=validate(EndReasonVO.STOPPED,List.of(item(1,event(1,EvidenceKindVO.DEMO_REVEALED),event(2,EvidenceKindVO.REPLAY)),unopened(2),unopened(3)));
        assertEquals(new CountsVO(3,0,0,0,0,1,0,2,1,1),stopped.counts());assertNull(stopped.rewardKind());
        var skipped=validate(EndReasonVO.FINISHED,List.of(item(1,event(1,EvidenceKindVO.DEMO_REVEALED),event(2,EvidenceKindVO.SKIP)),item(2,answer(1,wrong),event(2,EvidenceKindVO.DEMO_REVEALED),event(3,EvidenceKindVO.SKIP)),item(3,answer(1,correct))));
        assertEquals(new CountsVO(3,2,1,1,0,2,2,0,0,0),skipped.counts());assertEquals(AttemptStateVO.FINISHED_WITH_SKIPS,skipped.state());assertNull(skipped.rewardKind());
    }
    @Test void replayBeforeFirstAnswerDoesNotPenalizeIndependentCorrectness() {
        var result=validate(EndReasonVO.FINISHED,List.of(item(1,event(1,EvidenceKindVO.REPLAY),event(2,EvidenceKindVO.REPLAY),answer(3,correct)),item(2,answer(1,correct)),item(3,answer(1,correct))));
        assertEquals(new CountsVO(3,3,3,3,0,0,0,0,0,2),result.counts());assertEquals(RewardKindVO.LEAF,result.rewardKind());
    }
    @Test void everyKindAfterCorrectSkipOrDemoCompletionIsRejected() {
        for(var terminal:List.of(List.of(answer(1,correct)),List.of(event(1,EvidenceKindVO.SKIP)),List.of(event(1,EvidenceKindVO.DEMO_REVEALED),event(2,EvidenceKindVO.DEMO_COMPLETED))))for(var kind:EvidenceKindVO.values()) {
            var events=new ArrayList<>(terminal);int seq=events.size()+1;events.add(kind==EvidenceKindVO.ANSWER?answer(seq,correct):event(seq,kind));
            invalid("items[item1].events[seq="+seq+"]",()->validate(EndReasonVO.FINISHED,List.of(item(1,events.toArray(EvidenceEventVO[]::new)),item(2,answer(1,correct)),item(3,answer(1,correct)))));
        }
    }
    @Test void hintsCompletionBeforeDisclosureAndRepeatedDisclosureAreIllegal() {
        for(var events:List.of(List.of(event(1,EvidenceKindVO.HINT_REVEALED)),List.of(event(1,EvidenceKindVO.DEMO_COMPLETED)),List.of(event(1,EvidenceKindVO.DEMO_REVEALED),event(2,EvidenceKindVO.DEMO_REVEALED)),List.of(event(1,EvidenceKindVO.DEMO_REVEALED),answer(2,wrong)),List.of(event(1,EvidenceKindVO.DEMO_REVEALED),answer(2,correct))))
            invalid("items[item1].events",()->validate(EndReasonVO.STOPPED,List.of(item(1,events.toArray(EvidenceEventVO[]::new)),unopened(2),unopened(3))));
        invalid("events[seq=1]",()->new EvidenceEventVO(1,EvidenceKindVO.DEMO_COMPLETED,new OrderAnswerVO(correct)));
    }
    @Test void cardinalityDuplicateUnknownAndWrongAnswerUnionCannotBeAccepted() {
        for(var cards:List.of(List.of("c1","c2"),List.of("c1","c1","c3"),List.of("c1","c2","c3","c4")))invalid("answer.orderedCardIds",()->new OrderAnswerVO(cards));
        for(var cards:List.of(List.of("c1","c2","unknown"),List.of("C1","c2","c3"),List.of(" c1 ","c2","c3")))invalid("items[item1].events[seq=1].answer.orderedCardIds",()->validate(EndReasonVO.STOPPED,List.of(item(1,answer(1,cards)),unopened(2),unopened(3))));
        invalid("items[item1].events[seq=1].answer",()->validate(EndReasonVO.STOPPED,List.of(item(1,new EvidenceEventVO(1,EvidenceKindVO.ANSWER,new SelectAnswerVO("c1"))),unopened(2),unopened(3))));
    }
    @Test void commonPrefixSequenceTerminalAndWallclockRulesApplyToOrder() {
        invalid("items[item2]",()->validate(EndReasonVO.STOPPED,List.of(item(1,answer(1,wrong)),item(2,event(1,EvidenceKindVO.SKIP)),unopened(3))));
        invalid("items[item2]",()->validate(EndReasonVO.STOPPED,List.of(unopened(1),item(2,event(1,EvidenceKindVO.REPLAY)),unopened(3))));
        invalid("items[item1].events[seq=2]",()->validate(EndReasonVO.STOPPED,List.of(item(1,event(2,EvidenceKindVO.REPLAY)),unopened(2),unopened(3))));
        var done=List.of(item(1,answer(1,correct)),item(2,answer(1,correct)),item(3,answer(1,correct)));invalid("endReason",()->validate(EndReasonVO.STOPPED,done));
        var e=envelope(EndReasonVO.FINISHED,done);var reverse=new AttemptEnvelopeEntity(e.attemptId(),e.contextId(),e.activity(),1,e.deviceId(),now.plusSeconds(60),now,e.activeMs(),e.endReason(),e.items());assertEquals(AttemptStateVO.COMPLETED,service.validate(activity,settings,reverse).state());
        invalid("endReason",()->validate(EndReasonVO.FINISHED,List.of(unopened(1),unopened(2),unopened(3))));
    }
    @Test void twoChoiceSettingsNeverRemoveCardsAndRegistryHasNoVersionFallback() {
        assertEquals(3,activity.items().getFirst().options().size());assertEquals(OutcomeKindVO.CORRECT_FIRST,validate(EndReasonVO.FINISHED,List.of(item(1,answer(1,correct)),item(2,answer(1,correct)),item(3,answer(1,correct)))).items().getFirst().outcome());
        var registry=new EvidenceValidatorRegistry(List.of(new SelectOneEvidenceValidator(),new OrderStepsEvidenceValidator()));assertInstanceOf(OrderStepsEvidenceValidator.class,registry.forType("ORDER_STEPS",1,1));assertInstanceOf(SelectOneEvidenceValidator.class,registry.forType("SELECT_ONE",1,1));invalid("format",()->registry.forType("ORDER_STEPS",2,1));invalid("format",()->registry.forType("ORDER_STEPS",1,2));invalid("format",()->registry.forType("FUTURE",1,1));assertThrows(IllegalArgumentException.class,()->new EvidenceValidatorRegistry(List.of(new OrderStepsEvidenceValidator(),new OrderStepsEvidenceValidator())));
    }
    @Test void answerListIsImmutableAndNfcNormalizesWithoutSortingOrTrimming() {
        var input=new ArrayList<>(List.of("cafe\u0301"," c2 ","c1"));var answer=new OrderAnswerVO(input);input.clear();assertEquals(List.of("caf\u00e9"," c2 ","c1"),answer.orderedCardIds());assertThrows(UnsupportedOperationException.class,()->answer.orderedCardIds().clear());invalid("answer.orderedCardIds",()->new OrderAnswerVO(List.of("caf\u00e9","cafe\u0301","c1")));
    }
    @Test void maximumReplayEvidenceStaysUnfinishedWithoutInventingSubmission() {
        var events=java.util.stream.IntStream.rangeClosed(1,2000).mapToObj(i->event(i,EvidenceKindVO.REPLAY)).toList();var result=validate(EndReasonVO.STOPPED,List.of(new ItemEvidenceEntity("item1",true,0,events),unopened(2),unopened(3)));assertEquals(new CountsVO(3,0,0,0,0,0,0,2,1,2000),result.counts());
        var tooMany=new ArrayList<>(events);tooMany.add(event(2001,EvidenceKindVO.REPLAY));invalid("items[item1].events",()->new ItemEvidenceEntity("item1",true,0,tooMany));
    }
    private void invalid(String path,Runnable action){var error=assertThrows(BusinessException.class,action::run);assertEquals("INVALID_EVIDENCE",error.code());assertTrue(error.fieldErrors().keySet().stream().anyMatch(k->k.startsWith(path)),"Error must locate "+path);}
    private EvidenceEventVO answer(int seq,List<String> cards){return new EvidenceEventVO(seq,EvidenceKindVO.ANSWER,new OrderAnswerVO(cards));}
    private EvidenceEventVO event(int seq,EvidenceKindVO kind){return new EvidenceEventVO(seq,kind,null);}
    private ItemEvidenceEntity item(int id,EvidenceEventVO... events){return new ItemEvidenceEntity("item"+id,true,100,List.of(events));}
    private ItemEvidenceEntity unopened(int id){return new ItemEvidenceEntity("item"+id,false,0,List.of());}
    private ValidatedAttemptVO validate(EndReasonVO reason,List<ItemEvidenceEntity> items){return service.validate(activity,settings,envelope(reason,items));}
    private AttemptEnvelopeEntity envelope(EndReasonVO reason,List<ItemEvidenceEntity> items){return new AttemptEnvelopeEntity(UUID.randomUUID(),new ContextId(UUID.randomUUID()),activity.key(),1,UUID.randomUUID(),now,now,items.stream().mapToLong(ItemEvidenceEntity::activeMs).sum(),reason,items);}
    private ActivityVersionAggregate activity(List<String> correctOrder){
        String image="/content/unit-order/v1/image.svg",audio="/content/unit-order/v1/audio.wav",hash="0".repeat(64);var cards=List.of(new ActivityChoiceVO("c1","One",image,null),new ActivityChoiceVO("c2","Two",image,null),new ActivityChoiceVO("c3","Three",image,null));
        List<ActivityItemEntity> items=java.util.stream.IntStream.rangeClosed(1,3).mapToObj(i->(ActivityItemEntity)new OrderItemEntity("item"+i,"Order three steps.",audio,cards,correctOrder)).toList();return new ActivityVersionAggregate(new ActivityKeyVO("unit-order",1),"Order", "ORDER_STEPS",1,"en",items,List.of(new ContentResourceVO(image,hash,1,"image/svg+xml"),new ContentResourceVO(audio,hash,1,"audio/wav")),hash);
    }
}
