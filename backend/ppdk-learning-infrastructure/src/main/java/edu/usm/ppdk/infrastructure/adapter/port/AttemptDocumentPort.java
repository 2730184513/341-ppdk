package edu.usm.ppdk.infrastructure.adapter.port;

import edu.usm.ppdk.domain.curriculum.model.valobj.ActivityKeyVO;
import edu.usm.ppdk.domain.learning.adapter.port.IAttemptDocumentPort;
import edu.usm.ppdk.domain.learning.model.entity.*;
import edu.usm.ppdk.domain.learning.model.valobj.*;
import edu.usm.ppdk.types.common.ContextId;
import edu.usm.ppdk.types.exception.BusinessException;
import tools.jackson.core.StreamReadFeature;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;
import java.util.*;
import java.util.regex.Pattern;

/** Validate the document shape and encode canonical JSON. Event replay belongs elsewhere, and jsonb text is not canonical input. */
public final class AttemptDocumentPort implements IAttemptDocumentPort {
    private final JsonMapper json=JsonMapper.builder().enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION).enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS).build();
    private static final DateTimeFormatter UTC_MILLIS=new DateTimeFormatterBuilder().appendInstant(3).toFormatter();
    private static final Pattern DATE=Pattern.compile("^(\\d{4}-\\d{2}-\\d{2}[Tt]\\d{2}:\\d{2}:\\d{2})(?:\\.(\\d+))?([Zz]|[+-]\\d{2}:\\d{2})$");
    public AttemptEnvelopeEntity decode(Map<String,Object> document) {return decodeObject(document);}
    public AttemptEnvelopeEntity read(String document) {return decodeObject(object(json.readValue(document,Object.class),"$"));}
    private AttemptEnvelopeEntity decodeObject(Map<?,?> d) {
        fields(d,Set.of("attemptId","contextId","activityId","activityVersion","payloadVersion","deviceId","startedAt","endedAt","activeMs","endReason","items"),"$");
        String activity=text(d,"activityId","activityId",64);
        if(!activity.matches("[a-z][a-z0-9-]{0,63}"))throw invalid("activityId");
        int version=(int)number(d,"activityVersion","activityVersion",1,Integer.MAX_VALUE);
        int payload=(int)number(d,"payloadVersion","payloadVersion",1,1);
        String reason=text(d,"endReason","endReason",16);if(!Set.of("FINISHED","STOPPED").contains(reason))throw invalid("endReason");
        var values=array(d.get("items"),"items",1,20);var items=new ArrayList<ItemEvidenceEntity>();
        for(int i=0;i<values.size();i++)items.add(readItem(object(values.get(i),"items["+i+"]"),"items["+i+"]"));
        return new AttemptEnvelopeEntity(uuid(d,"attemptId"),new ContextId(uuid(d,"contextId")),new ActivityKeyVO(activity,version),payload,uuid(d,"deviceId"),
                instant(text(d,"startedAt","startedAt",Integer.MAX_VALUE),"startedAt"),instant(text(d,"endedAt","endedAt",Integer.MAX_VALUE),"endedAt"),number(d,"activeMs","activeMs",0,EvidenceRules.MAX_ACTIVE_MS),EndReasonVO.valueOf(reason),items);
    }
    private ItemEvidenceEntity readItem(Map<?,?> item,String path) {
        fields(item,Set.of("itemId","visited","activeMs","events"),path);var input=array(item.get("events"),path+".events",0,2000);var events=new ArrayList<EvidenceEventVO>();
        for(int i=0;i<input.size();i++) {
            String at=path+".events["+i+"]";var e=object(input.get(i),at);String kind=text(e,"kind",at+".kind",32);
            EvidenceKindVO eventKind;try {eventKind=EvidenceKindVO.valueOf(kind);}catch(IllegalArgumentException unknown){throw invalid(at+".kind");}
            fields(e,eventKind==EvidenceKindVO.ANSWER?Set.of("seq","kind","answer"):Set.of("seq","kind"),at);
            EvidenceAnswerVO answer=null;
            if(eventKind==EvidenceKindVO.ANSWER) {
                var a=object(e.get("answer"),at+".answer");String type=text(a,"type",at+".answer.type",32);
                if(type.equals("SELECT_ONE")) {fields(a,Set.of("type","selectedChoiceId"),at+".answer");answer=new SelectAnswerVO(text(a,"selectedChoiceId",at+".answer.selectedChoiceId",64));}
                else if(type.equals("ORDER_STEPS")) {
                    fields(a,Set.of("type","orderedCardIds"),at+".answer");var cards=array(a.get("orderedCardIds"),at+".answer.orderedCardIds",3,3).stream().map(v->string(v,at+".answer.orderedCardIds",64)).toList();
                    if(cards.stream().distinct().count()!=3)throw invalid(at+".answer.orderedCardIds");answer=new OrderAnswerVO(cards);
                } else throw invalid(at+".answer.type");
            }
            events.add(new EvidenceEventVO((int)number(e,"seq",at+".seq",1,Integer.MAX_VALUE),eventKind,answer));
        }
        Object visited=item.get("visited");if(!(visited instanceof Boolean))throw invalid(path+".visited");
        return new ItemEvidenceEntity(text(item,"itemId",path+".itemId",64),(Boolean)visited,number(item,"activeMs",path+".activeMs",0,EvidenceRules.MAX_ACTIVE_MS),events);
    }
    public CanonicalEvidenceVO canonicalize(AttemptEnvelopeEntity e) {
        var map=new TreeMap<String,Object>();map.put("attemptId",e.attemptId().toString());map.put("contextId",e.contextId().value().toString());map.put("deviceId",e.deviceId().toString());
        map.put("activityId",e.activity().id());map.put("activityVersion",e.activity().version());map.put("payloadVersion",e.payloadVersion());map.put("startedAt",UTC_MILLIS.format(e.startedAt()));map.put("endedAt",UTC_MILLIS.format(e.endedAt()));
        map.put("activeMs",e.activeMs());map.put("endReason",e.endReason().name());map.put("items",e.items().stream().map(this::item).toList());
        String text=json.writeValueAsString(map);return new CanonicalEvidenceVO(text,ActivityDefinitionCodec.sha256(text.getBytes(StandardCharsets.UTF_8)));
    }
    private Map<String,Object> item(ItemEvidenceEntity i) {
        return new TreeMap<>(Map.of("itemId",i.itemId(),"visited",i.visited(),"activeMs",i.activeMs(),"events",i.events().stream().map(e->{
            var map=new TreeMap<String,Object>();map.put("seq",e.seq());map.put("kind",e.kind().name());
            if(e.answer() instanceof SelectAnswerVO select)map.put("answer",new TreeMap<>(Map.of("type",select.type(),"selectedChoiceId",select.selectedChoiceId())));
            else if(e.answer() instanceof OrderAnswerVO order)map.put("answer",new TreeMap<>(Map.of("type",order.type(),"orderedCardIds",order.orderedCardIds())));return map;
        }).toList()));
    }
    public String writeItem(ItemEvidenceEntity item) {return json.writeValueAsString(item(item));}
    public Map<String,Object> document(AttemptEnvelopeEntity evidence) {return Collections.unmodifiableMap(json.readValue(canonicalize(evidence).text(),Map.class));}
    public String writeCounts(CountsVO c) {return json.writeValueAsString(new TreeMap<>(Map.of("plannedItems",c.plannedItems(),"firstSubmitted",c.firstSubmitted(),"firstCorrectUnassisted",c.firstCorrectUnassisted(),"resolvedItems",c.resolvedItems(),"hintedItems",c.hintedItems(),"demonstratedItems",c.demonstratedItems(),"skippedItems",c.skippedItems(),"unattemptedItems",c.unattemptedItems(),"unfinishedItems",c.unfinishedItems(),"replayCount",c.replayCount())));}
    public CountsVO readCounts(String text) {
        var m=object(json.readValue(text,Object.class),"counts");fields(m,Set.of("plannedItems","firstSubmitted","firstCorrectUnassisted","resolvedItems","hintedItems","demonstratedItems","skippedItems","unattemptedItems","unfinishedItems","replayCount"),"counts");
        return new CountsVO(count(m,"plannedItems"),count(m,"firstSubmitted"),count(m,"firstCorrectUnassisted"),count(m,"resolvedItems"),count(m,"hintedItems"),count(m,"demonstratedItems"),count(m,"skippedItems"),count(m,"unattemptedItems"),count(m,"unfinishedItems"),count(m,"replayCount"));
    }
    public List<ItemOutcomeVO> readOutcomes(String text,AttemptEnvelopeEntity envelope) {
        var values=array(json.readValue(text,Object.class),"results",1,20);if(values.size()!=envelope.items().size())throw new IllegalStateException("Stored item results are incomplete");
        var result=new ArrayList<ItemOutcomeVO>();
        for(int n=0;n<values.size();n++) {
            var row=object(values.get(n),"results");var raw=envelope.items().get(n);
            if(count(row,"position")!=n+1 || !Objects.equals(row.get("itemId"),raw.itemId()) || !Objects.equals(row.get("visited"),raw.visited())
                    || !Objects.equals(row.get("evidence"),json.readValue(writeItem(raw),Object.class)))throw new IllegalStateException("Stored item identity or evidence mismatch");
            result.add(new ItemOutcomeVO(raw.itemId(),OutcomeKindVO.valueOf(((String)row.get("outcome")).toUpperCase(Locale.ROOT)),flag(row,"firstSubmitted"),flag(row,"firstCorrectUnassisted"),flag(row,"hinted"),flag(row,"demonstrated"),Math.toIntExact(count(row,"replayCount")),count(row,"activeMs")));
        }
        return List.copyOf(result);
    }
    public boolean sameJson(String a,String b) {return json.readValue(a,Object.class).equals(json.readValue(b,Object.class));}
    private long count(Map<?,?> m,String key) {return number(m,key,key,0,Long.MAX_VALUE);}
    private boolean flag(Map<?,?> m,String key) {if(!(m.get(key) instanceof Boolean b))throw invalid(key);return b;}
    private static BusinessException invalid(String path) {return BusinessException.invalid(path,"Document field is missing, unsupported or outside its allowed range");}
    private Map<?,?> object(Object value,String path) {if(!(value instanceof Map<?,?> m))throw invalid(path);return m;}
    private List<?> array(Object value,String path,int min,int max) {if(!(value instanceof List<?> list) || list.size()<min || list.size()>max)throw invalid(path);return list;}
    private void fields(Map<?,?> map,Set<String> fields,String path) {if(!map.keySet().equals(fields))throw invalid(path);}
    private String text(Map<?,?> m,String key,String path,int max) {return string(m.get(key),path,max);}
    private String string(Object value,String path,int max) {
        if(!(value instanceof String s) || s.isEmpty() || s.codePointCount(0,s.length())>max)throw invalid(path);
        for(int i=0;i<s.length();i++){char c=s.charAt(i);if(Character.isHighSurrogate(c)){if(++i==s.length() || !Character.isLowSurrogate(s.charAt(i)))throw invalid(path);}else if(Character.isLowSurrogate(c)||c==0)throw invalid(path);}
        return Normalizer.normalize(s,Normalizer.Form.NFC);
    }
    private long number(Map<?,?> m,String key,String path,long min,long max) {Object v=m.get(key);if(!(v instanceof Integer || v instanceof Long))throw invalid(path);long n=((Number)v).longValue();if(n<min || n>max)throw invalid(path);return n;}
    private UUID uuid(Map<?,?> m,String key) {
        Object value=m.get(key);if(!(value instanceof String text))throw invalid(key);if(!text.matches("(?i)[a-f0-9]{8}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{12}"))throw new BusinessException("MALFORMED_REQUEST","Invalid UUID syntax");return UUID.fromString(text);
    }
    private Instant instant(String value,String path) {
        var match=DATE.matcher(value);if(!match.matches())throw invalid(path);
        String fraction=match.group(2);if(fraction!=null && fraction.length()>3 && fraction.substring(3).chars().anyMatch(c->c!='0'))throw invalid(path);
        String millis=fraction==null?"000":(fraction+"000").substring(0,3);String zone=match.group(3);
        try {
            var local=LocalDateTime.parse(match.group(1).replace('t','T')+"."+millis);int offset=0;
            if(!zone.equalsIgnoreCase("Z")){int hours=Integer.parseInt(zone.substring(1,3)),minutes=Integer.parseInt(zone.substring(4));if(hours>23 || minutes>59)throw invalid(path);offset=(hours*3600+minutes*60)*(zone.charAt(0)=='-'?-1:1);}
            var normalized=local.toInstant(ZoneOffset.UTC).minusSeconds(offset);
            // The canonical UTC value must still decode as a date-time with a four-digit year when the client retries.
            int year=normalized.atOffset(ZoneOffset.UTC).getYear();if(year<0 || year>9999)throw invalid(path);
            return normalized;
        } catch(DateTimeException|NumberFormatException bad){throw invalid(path);}
    }
}
