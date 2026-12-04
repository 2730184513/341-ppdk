package edu.usm.ppdk.domain.learning.model.valobj;

import edu.usm.ppdk.domain.curriculum.model.valobj.ContentRules;
import edu.usm.ppdk.types.exception.BusinessException;
import java.time.Instant;
import java.util.List;
import java.util.Map;

/** Validate the evidence itself without querying the context, repository, wall clock, or protocol objects. */
public final class EvidenceRules {
    public static final long MAX_ACTIVE_MS=86_400_000L;
    private EvidenceRules() { }
    public static BusinessException invalid(String path,String message) {
        return new BusinessException("INVALID_EVIDENCE",message,Map.of(path,message));
    }
    public static String text(String value,String path) {
        try {return ContentRules.text(value,64,path);}
        catch(BusinessException bad) {throw invalid(path,"Evidence identifier is missing, too long or invalid Unicode");}
    }
    public static long duration(long value,String path) {
        if(value<0 || value>MAX_ACTIVE_MS)throw invalid(path,"Active duration is outside the supported range");return value;
    }
    public static Instant timestamp(Instant value,String path) {
        if(value==null || value.getNano()%1_000_000!=0)throw invalid(path,"A millisecond-precision instant is required");return value;
    }
    public static <T> List<T> copy(List<T> values,int min,int max,String path) {
        if(values==null || values.size()<min || values.size()>max || values.stream().anyMatch(v->v==null))throw invalid(path,"Evidence collection has an invalid size or value");
        return List.copyOf(values);
    }
}
