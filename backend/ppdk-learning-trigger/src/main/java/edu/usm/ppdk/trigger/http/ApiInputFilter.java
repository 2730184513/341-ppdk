package edu.usm.ppdk.trigger.http;

import edu.usm.ppdk.types.exception.BusinessException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.filter.OncePerRequestFilter;
import tools.jackson.core.StreamReadFeature;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.DeserializationFeature;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Set;

public final class ApiInputFilter extends OncePerRequestFilter {
    public static final String BODY = "ppdk.jsonBody";
    private final JsonMapper json = JsonMapper.builder().enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS).build();

    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain) throws ServletException, IOException {
        if (!request.getRequestURI().startsWith("/api/v1/")) { chain.doFilter(request, response); return; }
        if (request.getRequestURI().startsWith("/api/v1/auth/") && request.getQueryString() != null && !request.getQueryString().isEmpty()) {
            throw new BusinessException("MALFORMED_REQUEST", "Unknown query parameter");
        }
        if (Set.of("POST", "PUT", "PATCH", "DELETE").contains(request.getMethod())) {
            int limit = request.getRequestURI().startsWith("/api/v1/attempts/") ? 1048576 : 65536;
            if (request.getContentLengthLong() > limit) throw new BusinessException("PAYLOAD_TOO_LARGE", "Request body exceeds its transport limit");
            byte[] bytes = request.getInputStream().readNBytes(limit + 1);
            if (bytes.length > limit) throw new BusinessException("PAYLOAD_TOO_LARGE", "Request body exceeds its transport limit");
            if (bytes.length > 0) {
                String type = request.getContentType();
                if (type == null || !type.split(";", 2)[0].trim().equalsIgnoreCase("application/json")) {
                    throw new BusinessException("MALFORMED_REQUEST", "JSON content type is required");
                }
                Object body;
                try {
                    // Disable UTF-16 and UTF-32 autodetection to enforce the UTF-8 protocol and byte limit.
                    String document=StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                            .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes)).toString();
                    if(document.startsWith("\uFEFF"))document=document.substring(1);
                    body = json.readValue(document, Object.class);
                }
                catch (RuntimeException | CharacterCodingException failure) { throw new BusinessException("MALFORMED_REQUEST", "Malformed UTF-8 or duplicate-key JSON"); }
                if (!(body instanceof Map<?, ?>)) throw BusinessException.invalid("$", "A JSON object is required");
                request.setAttribute(BODY, body);
            }
        }
        chain.doFilter(request, response);
    }
}
