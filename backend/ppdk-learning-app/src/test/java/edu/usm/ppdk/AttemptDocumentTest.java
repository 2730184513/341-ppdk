package edu.usm.ppdk;
import edu.usm.ppdk.infrastructure.adapter.port.AttemptDocumentPort;
import edu.usm.ppdk.types.exception.BusinessException;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class AttemptDocumentTest {
    final JsonMapper json=JsonMapper.builder().build();final AttemptDocumentPort documents=new AttemptDocumentPort();
    @Test void exactRetainedCanonicalVectorMatchesActualProductionBytesAndHash() throws Exception {
        try(var input=getClass().getClassLoader().getResourceAsStream("evidence-fixtures/replay-vectors.json")) {
            assertNotNull(input);var vector=json.readValue(input,Map.class);Map<String,Object> request=copy((Map<?,?>)vector.get("baseRequest"));
            var canonical=documents.canonicalize(documents.decode(request));assertEquals(vector.get("canonicalText"),canonical.text());assertEquals(vector.get("sha256"),canonical.sha256());
            for(String field:List.of("attemptId","contextId","deviceId"))request.put(field,((String)request.get(field)).toUpperCase(Locale.ROOT));
            request.put("startedAt","2026-10-15T08:00:00.000000000000+08:00");request.put("endedAt","2026-10-14T23:00:05.000000-01:00");
            assertEquals(canonical,documents.canonicalize(documents.decode(new TreeMap<>(request))));
            request.put("activeMs",5001);assertNotEquals(canonical,documents.canonicalize(documents.decode(request)));
        }
    }
    @Test void semanticContentIsPreservedWhileStrictUnknownFieldsAndInvalidDateNumbersReject() throws Exception {
        try(var input=getClass().getClassLoader().getResourceAsStream("evidence-fixtures/replay-vectors.json")) {
            var vector=json.readValue(input,Map.class);var original=copy((Map<?,?>)vector.get("baseRequest"));
            for(String field:List.of("studentId","clientScore","rewardKind")) {var request=copy(original);request.put(field,"ignored-before");assertEquals("VALIDATION_FAILED",assertThrows(BusinessException.class,()->documents.decode(request)).code());}
            for(Object value:List.of(5000.0,true,"5000")){var request=copy(original);request.put("activeMs",value);assertThrows(BusinessException.class,()->documents.decode(request));}
            for(String date:List.of("2026-10-15T00:00:00","2026-02-30T00:00:00Z","2026-10-15T00:00:00.0001Z","2026-10-15T00:00:00+24:00","9999-12-31T23:59:59-23:59","0000-01-01T00:00:00+23:59")){var request=copy(original);request.put("startedAt",date);assertThrows(BusinessException.class,()->documents.decode(request));}
            var request=copy(original);request.put("endedAt","2026-10-14T00:00:00Z");assertTrue(documents.decode(request).endedAt().isBefore(documents.decode(request).startedAt()));
            var first=(Map<String,Object>)((List<?>)request.get("items")).getFirst();first.put("ignored",1);assertThrows(BusinessException.class,()->documents.decode(request));
        }
    }
    private Map<String,Object> copy(Map<?,?> value) {return json.readValue(json.writeValueAsString(value),Map.class);}
}
