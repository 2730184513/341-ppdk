package edu.usm.ppdk.trigger.http;

import edu.usm.ppdk.api.dto.SessionSecurityDTO;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.security.web.csrf.DefaultCsrfToken;
import java.util.UUID;

/** Read only the current secret supplied by the case. Only readCsrf may create an anonymous database session. */
public final class DatabaseCsrfTokenRepository implements CsrfTokenRepository {
    public CsrfToken loadToken(HttpServletRequest request) {
        var snapshot = (SessionSecurityDTO) request.getAttribute(SessionAuthenticationFilter.SESSION);
        return snapshot == null || snapshot.csrfToken() == null ? null : token(snapshot.csrfToken());
    }
    public CsrfToken generateToken(HttpServletRequest request) {
        // With no session, the unissued random placeholder stays out of the database. The login case rejects a missing session.
        return token(UUID.randomUUID().toString());
    }
    public void saveToken(CsrfToken token, HttpServletRequest request, HttpServletResponse response) { }
    private CsrfToken token(String value) { return new DefaultCsrfToken("X-CSRF-TOKEN", "_csrf", value); }
}
