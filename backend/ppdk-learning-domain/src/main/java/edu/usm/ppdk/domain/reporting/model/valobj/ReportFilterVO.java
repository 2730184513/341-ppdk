package edu.usm.ppdk.domain.reporting.model.valobj;
import edu.usm.ppdk.types.exception.BusinessException;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

/** Preserve the original report filter precision. Round bounds up to the equivalent millisecond when querying millisecond-granularity records. */
public record ReportFilterVO(Instant from,Instant to,String activityId) {
    private static final Instant MIN=Instant.parse("0000-01-01T00:00:00Z"),MAX=Instant.parse("9999-12-31T23:59:59.999999999Z");
    public ReportFilterVO {
        for(var time:new Instant[]{from,to})if(time!=null) {
            if(time.isBefore(MIN) || time.isAfter(MAX))throw BusinessException.invalid("filter","UTC boundary is outside the supported year range");
        }
        if(from!=null && to!=null && !to.isAfter(from))throw BusinessException.invalid("to","Exclusive upper bound must be later than from");
        if(activityId!=null && !activityId.matches("[a-z][a-z0-9-]{0,63}"))throw BusinessException.invalid("activityId","Invalid activity identifier");
    }
    public Instant queryFrom(){return ceilingMillis(from);}
    public Instant queryTo(){return ceilingMillis(to);}
    private static Instant ceilingMillis(Instant value) {
        if(value==null)return null;
        var floor=value.truncatedTo(ChronoUnit.MILLIS);
        return floor.equals(value)?value:floor.plusMillis(1);
    }
}
