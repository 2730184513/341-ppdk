package edu.usm.ppdk.trigger.http;

import edu.usm.ppdk.types.exception.BusinessException;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Collections;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.time.*;
import java.util.regex.Pattern;

/** Validate HTTP syntax and JSON shape here. Case and Domain validate business values and object authorization. */
public final class HttpInputs {
    private static final Pattern INSTANT=Pattern.compile("(?i)([0-9]{4}-[0-9]{2}-[0-9]{2}[T][0-9]{2}:[0-9]{2}:[0-9]{2})(?:\\.([0-9]{1,9}))?(Z|[+-][0-9]{2}:[0-9]{2})");
    private HttpInputs() { }
    public static Map<?,?> body(HttpServletRequest request) { return object(request.getAttribute(ApiInputFilter.BODY),"$"); }
    public static Map<?,?> object(Object input,String path) {
        if(!(input instanceof Map<?,?> value))throw BusinessException.invalid(path,"A JSON object is required");
        return value;
    }
    public static void fields(Map<?,?> body,Set<String> required,Set<String> optional,String path) {
        if(!body.keySet().containsAll(required) || body.keySet().stream().anyMatch(k -> !required.contains(k) && !optional.contains(k))) {
            throw BusinessException.invalid(path,"Missing or unknown fields");
        }
    }
    public static String text(Object value,String path) {
        if(!(value instanceof String text))throw BusinessException.invalid(path,"A string is required");
        return text;
    }
    public static int integer(Object value,String path) {
        if(!(value instanceof Integer number))throw BusinessException.invalid(path,"An integer is required");
        return number;
    }
    public static long longInteger(Object value,String path) {
        if(!(value instanceof Integer || value instanceof Long))throw BusinessException.invalid(path,"An integer is required");
        return ((Number)value).longValue();
    }
    public static boolean bool(Object value,String path) {
        if(!(value instanceof Boolean flag))throw BusinessException.invalid(path,"A boolean is required");
        return flag;
    }
    public static UUID uuid(String value) {
        if(value==null || !value.matches("(?i)[a-f0-9]{8}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{12}"))throw malformed("Invalid UUID syntax");
        return UUID.fromString(value);
    }
    public static int version(String value) {
        try { if(!value.matches("[0-9]+"))throw new NumberFormatException(); int number=Integer.parseInt(value);if(number<1)throw new NumberFormatException();return number; }
        catch(NumberFormatException bad){throw malformed("Invalid positive version syntax");}
    }
    public static void query(HttpServletRequest request,Set<String> allowed) {
        for(var entry:request.getParameterMap().entrySet()) {
            if(!allowed.contains(entry.getKey()) || entry.getValue().length!=1)throw malformed("Unknown or duplicate query parameter");
        }
    }
    public static int pageNumber(HttpServletRequest request,String key,int fallback) {
        String text=request.getParameter(key);if(text==null)return fallback;
        if(!text.matches("-?[0-9]+"))throw malformed("Invalid integer query syntax");
        try{return Integer.parseInt(text);}catch(NumberFormatException bad){throw BusinessException.invalid(key,"Pagination is outside the supported range");}
    }
    public static Instant instant(String value,String path) {
        if(value==null)return null;
        var match=INSTANT.matcher(value);
        if(!match.matches())throw BusinessException.invalid(path,"An explicit timezone date-time with supported precision is required");
        try {
            String fraction=match.group(2),zone=match.group(3);
            var local=LocalDateTime.parse(match.group(1).replace('t','T')+"."+(fraction==null?"000000000":(fraction+"000000000").substring(0,9)));
            int offset=0;
            if(!zone.equalsIgnoreCase("Z")){int hours=Integer.parseInt(zone.substring(1,3)),minutes=Integer.parseInt(zone.substring(4));if(hours>23 || minutes>59)throw new DateTimeException("Invalid offset");offset=(hours*3600+minutes*60)*(zone.charAt(0)=='-'?-1:1);}
            var instant=local.toInstant(ZoneOffset.UTC).minusSeconds(offset);int year=instant.atOffset(ZoneOffset.UTC).getYear();
            if(year<0 || year>9999)throw new DateTimeException("Invalid UTC year");return instant;
        }catch(DateTimeException|NumberFormatException bad){throw BusinessException.invalid(path,"Invalid date-time filter");}
    }
    public static long ifMatch(HttpServletRequest request) {
        var headers=Collections.list(request.getHeaders("If-Match"));
        if(headers.isEmpty())throw new BusinessException("PRECONDITION_REQUIRED","If-Match is required");
        if(headers.size()!=1 || !headers.getFirst().matches("\"[0-9]+\""))throw malformed("If-Match must be a single quoted version");
        String text=headers.getFirst();
        try{return Long.parseLong(text.substring(1,text.length()-1));}catch(NumberFormatException bad){throw malformed("If-Match version is outside the supported range");}
    }
    public static BusinessException malformed(String message) { return new BusinessException("MALFORMED_REQUEST",message); }
}
