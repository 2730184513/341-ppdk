package edu.usm.ppdk.trigger.http;

import edu.usm.ppdk.api.dto.LoginRequestDTO;
import edu.usm.ppdk.cases.learning.IContextTeacherCase;
import edu.usm.ppdk.types.exception.BusinessException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import java.util.Set;

@RestController
@Profile("db")
@RequestMapping("/api/v1/learning-contexts")
public final class ContextTeacherController {
    private final IContextTeacherCase contexts;
    public ContextTeacherController(IContextTeacherCase contexts) { this.contexts = contexts; }

    @PostMapping(value="/{contextId}/teacher-session", produces="application/json")
    public Object teacherSession(@PathVariable("contextId") String id, HttpServletRequest request, HttpServletResponse response) {
        HttpInputs.query(request, Set.of());
        var contextId = HttpInputs.uuid(id);
        var body = HttpInputs.body(request);
        HttpInputs.fields(body, Set.of("username", "password"), Set.of(), "$");
        String username = text(body.get("username"), "username", 100);
        String password = text(body.get("password"), "password", 256);
        var result = contexts.teacherSession(SessionCookies.caller(request), contextId, new LoginRequestDTO(username, password), request.getRemoteAddr());
        SessionCookies.set(response, result.credential());
        return IdentityController.wire(result.session());
    }
    @PostMapping(value="/{contextId}/resume", produces="application/json")
    public Object resume(@PathVariable("contextId") String id, HttpServletRequest request, HttpServletResponse response) {
        HttpInputs.query(request, Set.of());
        var contextId = HttpInputs.uuid(id);
        if (request.getAttribute(ApiInputFilter.BODY) != null) {
            throw BusinessException.invalid("$", "Resume does not accept a request body");
        }
        var result = contexts.resume(SessionCookies.caller(request), contextId);
        SessionCookies.set(response, result.credential());
        return IdentityController.wire(result.session());
    }
    private String text(Object value, String field, int max) {
        String text = HttpInputs.text(value, field);
        if (text.isEmpty() || text.codePointCount(0, text.length()) > max) {
            throw BusinessException.invalid(field, "Field length is invalid");
        }
        return text;
    }
}
