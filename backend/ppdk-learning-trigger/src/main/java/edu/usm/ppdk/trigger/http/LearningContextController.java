package edu.usm.ppdk.trigger.http;

import edu.usm.ppdk.api.dto.*;
import edu.usm.ppdk.cases.learning.ILearningContextCase;
import edu.usm.ppdk.types.exception.BusinessException;
import jakarta.servlet.http.*;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.*;
import java.util.Set;

@RestController
@Profile("db")
@RequestMapping("/api/v1/learning-contexts")
public final class LearningContextController {
    private final ILearningContextCase contexts;
    public LearningContextController(ILearningContextCase contexts) { this.contexts=contexts; }
    @PostMapping(produces="application/json")
    public ContextInfoResponseDTO prepare(HttpServletRequest request,HttpServletResponse response) {
        HttpInputs.query(request,Set.of());var body=HttpInputs.body(request);
        HttpInputs.fields(body,Set.of("contextId","studentId","planRevisionId","expectedProfileVersion","deviceId"),Set.of(),"$");
        var input=new PrepareContextRequestDTO(uuid(body.get("contextId"),"contextId"),uuid(body.get("studentId"),"studentId"),
                uuid(body.get("planRevisionId"),"planRevisionId"),HttpInputs.longInteger(body.get("expectedProfileVersion"),"expectedProfileVersion"),uuid(body.get("deviceId"),"deviceId"));
        var result=contexts.prepare(SessionCookies.caller(request),input);response.setStatus(result.created()?201:200);return result.context();
    }
    @GetMapping(value="/{contextId}", produces="application/json")
    public ContextInfoResponseDTO read(@PathVariable("contextId")String id,HttpServletRequest request) {
        HttpInputs.query(request,Set.of());return contexts.read(SessionCookies.caller(request),HttpInputs.uuid(id));
    }
    @GetMapping(value="/{contextId}/bundle", produces="application/json")
    public LearningBundleResponseDTO bundle(@PathVariable("contextId")String id,HttpServletRequest request) {
        HttpInputs.query(request,Set.of());return contexts.bundle(SessionCookies.caller(request),HttpInputs.uuid(id));
    }
    @PostMapping(value="/{contextId}/activate", produces="application/json")
    public ActivationReceiptResponseDTO activate(@PathVariable("contextId")String id,HttpServletRequest request) {
        HttpInputs.query(request,Set.of());var contextId=HttpInputs.uuid(id);var body=HttpInputs.body(request);
        HttpInputs.fields(body,Set.of("bundleDigest"),Set.of(),"$");String digest=HttpInputs.text(body.get("bundleDigest"),"bundleDigest");
        if(!digest.matches("[0-9a-f]{64}"))throw BusinessException.invalid("bundleDigest","A lowercase SHA-256 digest is required");
        return contexts.activate(SessionCookies.caller(request),contextId,digest);
    }
    @PostMapping(value="/{contextId}/close", produces="application/json")
    public ContextInfoResponseDTO close(@PathVariable("contextId")String id,HttpServletRequest request) {
        HttpInputs.query(request,Set.of());var contextId=HttpInputs.uuid(id);
        if(request.getAttribute(ApiInputFilter.BODY)!=null)throw BusinessException.invalid("$","Close does not accept a request body");
        return contexts.close(SessionCookies.caller(request),contextId);
    }
    private java.util.UUID uuid(Object value,String field) { return HttpInputs.uuid(HttpInputs.text(value,field)); }
}
