package edu.usm.ppdk.api.dto;

/** 过滤器早期只读视图；业务 Case 必须重新锁定会话验证，不能信任此对象授权写入。 */
public record SessionSecurityDTO(SessionResponseDTO session, String csrfToken) {
    @Override public String toString() { return "SessionSecurityDTO[redacted]"; }
}
