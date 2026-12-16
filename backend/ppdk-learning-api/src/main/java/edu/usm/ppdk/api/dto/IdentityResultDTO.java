package edu.usm.ppdk.api.dto;

/** 边界适配材料；只有 credential 用于 Set-Cookie，不能整体返回 HTTP。 */
public record IdentityResultDTO(SessionResponseDTO session, String csrfToken, String credential, boolean clearCookie) {
    @Override public String toString() { return "IdentityResultDTO[redacted]"; }
}
