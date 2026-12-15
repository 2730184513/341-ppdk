package edu.usm.ppdk.trigger.http;

import edu.usm.ppdk.api.dto.*;
import edu.usm.ppdk.cases.identity.IStudentCase;
import edu.usm.ppdk.types.exception.BusinessException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.*;
import java.util.Set;

@RestController
@Profile("db")
@RequestMapping("/api/v1/students")
public final class StudentController {
    private final IStudentCase students;
    public StudentController(IStudentCase students){this.students=students;}
    @PostMapping(produces="application/json")
    public StudentResponseDTO create(HttpServletRequest request,HttpServletResponse response) {
        HttpInputs.query(request,Set.of());
        var body=HttpInputs.body(request);HttpInputs.fields(body,Set.of("alias","avatarKey","settings"),Set.of(),"$");
        var settings=HttpInputs.object(body.get("settings"),"settings");
        HttpInputs.fields(settings,Set.of("optionCount","soundEnabled","celebrationEnabled","rewardKind"),Set.of(),"settings");
        var dto=new StudentCreateRequestDTO(HttpInputs.text(body.get("alias"),"alias"),HttpInputs.text(body.get("avatarKey"),"avatarKey"),
                new SupportSettingsDTO(HttpInputs.integer(settings.get("optionCount"),"settings.optionCount"),
                        HttpInputs.bool(settings.get("soundEnabled"),"settings.soundEnabled"),HttpInputs.bool(settings.get("celebrationEnabled"),"settings.celebrationEnabled"),
                        HttpInputs.text(settings.get("rewardKind"),"settings.rewardKind")));
        var result=students.create(SessionCookies.caller(request),dto);
        response.setStatus(201);response.setHeader("ETag","\""+result.version()+"\"");return result;
    }
    @GetMapping(value="/{studentId}", produces="application/json")
    public StudentResponseDTO read(@PathVariable("studentId")String id,HttpServletRequest request,HttpServletResponse response) {
        HttpInputs.query(request,Set.of());var result=students.read(SessionCookies.caller(request),HttpInputs.uuid(id));
        response.setHeader("ETag","\""+result.version()+"\"");return result;
    }
    @PatchMapping(value="/{studentId}", produces="application/json")
    public StudentResponseDTO update(@PathVariable("studentId")String id,HttpServletRequest request,HttpServletResponse response) {
        HttpInputs.query(request,Set.of());var student=HttpInputs.uuid(id);long expected=HttpInputs.ifMatch(request);
        var body=HttpInputs.body(request);HttpInputs.fields(body,Set.of(),Set.of("alias","avatarKey","settings","archived"),"$");
        SupportSettingsDTO settings=null;
        if(body.containsKey("settings")) {
            var s=HttpInputs.object(body.get("settings"),"settings");
            HttpInputs.fields(s,Set.of("optionCount","soundEnabled","celebrationEnabled","rewardKind"),Set.of(),"settings");
            settings=new SupportSettingsDTO(HttpInputs.integer(s.get("optionCount"),"settings.optionCount"),HttpInputs.bool(s.get("soundEnabled"),"settings.soundEnabled"),
                    HttpInputs.bool(s.get("celebrationEnabled"),"settings.celebrationEnabled"),HttpInputs.text(s.get("rewardKind"),"settings.rewardKind"));
        }
        var dto=new StudentPatchRequestDTO(body.containsKey("alias")?HttpInputs.text(body.get("alias"),"alias"):null,
                body.containsKey("avatarKey")?HttpInputs.text(body.get("avatarKey"),"avatarKey"):null,settings,
                body.containsKey("archived")?HttpInputs.bool(body.get("archived"),"archived"):null);
        var result=students.update(SessionCookies.caller(request),student,expected,dto);
        response.setHeader("ETag","\""+result.version()+"\"");return result;
    }
    @GetMapping(produces="application/json")
    public StudentPageResponseDTO list(HttpServletRequest request) {
        HttpInputs.query(request,Set.of("page","pageSize","includeArchived"));
        String archived=request.getParameter("includeArchived");
        if(archived!=null && !archived.equals("true") && !archived.equals("false"))throw HttpInputs.malformed("includeArchived requires literal true or false");
        int page=HttpInputs.pageNumber(request,"page",0),size=HttpInputs.pageNumber(request,"pageSize",20);
        if(page<0 || size<1 || size>50)throw BusinessException.invalid("page","Invalid pagination");
        return students.list(SessionCookies.caller(request),"true".equals(archived),page,size);
    }
}
