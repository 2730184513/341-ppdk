package edu.usm.ppdk.api.dto;

/** For case calls within this request only. Keep this object out of responses and business logs. */
public record CallerSecurityDTO(String credential, String csrfToken) {
    @Override public String toString() { return "CallerSecurityDTO[redacted]"; }
}
