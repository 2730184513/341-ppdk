package edu.usm.ppdk.api.dto;

/** 仅供请求内 Case 调用，不作为响应或业务日志序列化。 */
public record CallerSecurityDTO(String credential, String csrfToken) {
    @Override public String toString() { return "CallerSecurityDTO[redacted]"; }
}
