package edu.usm.ppdk.trigger.http;

import edu.usm.ppdk.api.dto.SessionSecurityDTO;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.security.web.csrf.DefaultCsrfToken;
import java.util.UUID;

/** 只读取 Case 提供的当前秘密；只有 readCsrf Case 能创建数据库匿名会话。 */
public final class DatabaseCsrfTokenRepository implements CsrfTokenRepository {
    public CsrfToken loadToken(HttpServletRequest request) {
        var snapshot = (SessionSecurityDTO) request.getAttribute(SessionAuthenticationFilter.SESSION);
        return snapshot == null || snapshot.csrfToken() == null ? null : token(snapshot.csrfToken());
    }
    public CsrfToken generateToken(HttpServletRequest request) {
        // 无会话时的未发布随机占位不会写库；login Case 还会拒绝缺失会话。
        return token(UUID.randomUUID().toString());
    }
    public void saveToken(CsrfToken token, HttpServletRequest request, HttpServletResponse response) { }
    private CsrfToken token(String value) { return new DefaultCsrfToken("X-CSRF-TOKEN", "_csrf", value); }
}
