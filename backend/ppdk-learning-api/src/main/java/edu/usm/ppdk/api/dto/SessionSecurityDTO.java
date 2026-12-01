package edu.usm.ppdk.api.dto;

/** Read-only view for the initial filter. A case must lock and validate the session again before authorizing a write. */
public record SessionSecurityDTO(SessionResponseDTO session, String csrfToken) {
    @Override public String toString() { return "SessionSecurityDTO[redacted]"; }
}
