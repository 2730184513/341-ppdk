package edu.usm.ppdk;

import edu.usm.ppdk.domain.curriculum.model.aggregate.ActivityVersionAggregate;
import edu.usm.ppdk.domain.curriculum.model.valobj.ActivityKeyVO;
import edu.usm.ppdk.domain.identity.model.valobj.*;
import edu.usm.ppdk.domain.learning.model.entity.*;
import edu.usm.ppdk.domain.learning.model.valobj.*;
import edu.usm.ppdk.domain.learning.service.impl.*;
import edu.usm.ppdk.infrastructure.adapter.port.ActivityDefinitionCodec;
import edu.usm.ppdk.types.common.ContextId;
import edu.usm.ppdk.types.exception.BusinessException;
import org.junit.jupiter.api.*;
import tools.jackson.databind.json.JsonMapper;
import java.time.Instant;
import java.util.*;
import java.util.stream.Stream;
import static org.junit.jupiter.api.Assertions.*;

/** JSON仅在测试适配器读取；实际生产纯领域服务对照既有独立oracle，无Spring/DB。 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class OrderEvidenceFixtureTest {
    final JsonMapper json=JsonMapper.builder().build();
    final EvidenceValidationServiceImpl service=new EvidenceValidationServiceImpl(new EvidenceValidatorRegistry(List.of(new SelectOneEvidenceValidator(),new OrderStepsEvidenceValidator())));
    final Map<ActivityKeyVO,ActivityVersionAggregate> activities=new HashMap<>();
    Map<?,?> golden,invalid;SupportSettingsVO settings;
    @BeforeAll void load() throws Exception {
        golden=read("evidence-fixtures/golden-attempts.json");invalid=read("evidence-fixtures/invalid-attempts.json");
        var codec=new ActivityDefinitionCodec();
        for(var value:(List<?>)read("seed/activities.json").get("activities")){var activity=codec.read(json.writeValueAsString(value));activities.put(activity.key(),activity);}
        var s=(Map<?,?>)((Map<?,?>)golden.get("preconditions")).get("settings");
        settings=new SupportSettingsVO(number(s,"optionCount").intValue(),(Boolean)s.get("soundEnabled"),(Boolean)s.get("celebrationEnabled"),RewardKindVO.valueOf((String)s.get("rewardKind")));
    }
    @TestFactory Stream<DynamicTest> goldenSixAndSevenMatchEveryOracleField() {
        var cases=((List<?>)golden.get("cases")).stream().map(v->(Map<?,?>)v).filter(c->((Map<?,?>)c.get("request")).get("activityId").equals("daily-sequences")).toList();
        assertEquals(Set.of("GOLD-06","GOLD-07"),cases.stream().map(c->(String)c.get("id")).collect(java.util.stream.Collectors.toSet()));
        return cases.stream().map(c->DynamicTest.dynamicTest((String)c.get("id"),()->{
            var request=envelope((Map<?,?>)c.get("request"));var result=service.validate(activities.get(request.activity()),settings,request);var expected=(Map<?,?>)c.get("expected");
            assertEquals(expected.get("state"),result.state().wireValue());
            assertEquals(expected.get("itemOutcomes"),result.items().stream().map(i->i.outcome().wireValue()).toList());
            assertEquals(expected.get("rewardKind"),result.rewardKind()==null?null:result.rewardKind().name());
            var counts=(Map<?,?>)expected.get("counts");
            assertEquals(new CountsVO(n(counts,"plannedItems"),n(counts,"firstSubmitted"),n(counts,"firstCorrectUnassisted"),n(counts,"resolvedItems"),n(counts,"hintedItems"),n(counts,"demonstratedItems"),n(counts,"skippedItems"),n(counts,"unattemptedItems"),n(counts,"unfinishedItems"),n(counts,"replayCount")),result.counts());
            assertSame(request,result.evidence());
            for(int i=0;i<result.items().size();i++){assertEquals(request.items().get(i).itemId(),result.items().get(i).itemId());assertEquals(request.items().get(i).activeMs(),result.items().get(i).activeMs());}
        }));
    }
    @TestFactory Stream<DynamicTest> fixedOrderSemanticFailuresAreRejectedByProductionDomain() {
        var cases=((List<?>)invalid.get("cases")).stream().map(v->(Map<?,?>)v).filter(c->((Map<?,?>)c.get("request")).get("activityId").equals("daily-sequences") && c.get("expectedCode").equals("INVALID_EVIDENCE")).toList();
        assertEquals(2,cases.size());
        return cases.stream().map(c->DynamicTest.dynamicTest((String)c.get("id"),()->{
            var request=envelope((Map<?,?>)c.get("request"));var error=assertThrows(BusinessException.class,()->service.validate(activities.get(request.activity()),settings,request));
            assertEquals(c.get("expectedCode"),error.code());assertFalse(error.fieldErrors().isEmpty());
        }));
    }
    private Map<?,?> read(String resource) throws Exception {
        try(var input=getClass().getClassLoader().getResourceAsStream(resource)){assertNotNull(input,resource);return json.readValue(input,Map.class);}
    }
    private AttemptEnvelopeEntity envelope(Map<?,?> r) {
        var items=((List<?>)r.get("items")).stream().map(v->{var item=(Map<?,?>)v;
            var events=((List<?>)item.get("events")).stream().map(e->{var event=(Map<?,?>)e;EvidenceAnswerVO answer=null;
                if(event.containsKey("answer")){var a=(Map<?,?>)event.get("answer");answer=a.get("type").equals("SELECT_ONE")?new SelectAnswerVO((String)a.get("selectedChoiceId")):new OrderAnswerVO(((List<?>)a.get("orderedCardIds")).stream().map(String.class::cast).toList());}
                return new EvidenceEventVO(number(event,"seq").intValue(),EvidenceKindVO.valueOf((String)event.get("kind")),answer);
            }).toList();
            return new ItemEvidenceEntity((String)item.get("itemId"),(Boolean)item.get("visited"),n(item,"activeMs"),events);
        }).toList();
        return new AttemptEnvelopeEntity(UUID.fromString((String)r.get("attemptId")),new ContextId(UUID.fromString((String)r.get("contextId"))),new ActivityKeyVO((String)r.get("activityId"),number(r,"activityVersion").intValue()),number(r,"payloadVersion").intValue(),UUID.fromString((String)r.get("deviceId")),Instant.parse((String)r.get("startedAt")),Instant.parse((String)r.get("endedAt")),n(r,"activeMs"),EndReasonVO.valueOf((String)r.get("endReason")),items);
    }
    private Number number(Map<?,?> value,String key) {return (Number)value.get(key);}
    private long n(Map<?,?> value,String key) {return number(value,key).longValue();}
}
