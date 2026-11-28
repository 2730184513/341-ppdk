package edu.usm.ppdk.api.dto;

/** Data for the boundary adapter. Only the credential goes into Set-Cookie. Keep the full object out of HTTP responses. */
public record IdentityResultDTO(SessionResponseDTO session, String csrfToken, String credential, boolean clearCookie) {
    @Override public String toString() { return "IdentityResultDTO[redacted]"; }
}
