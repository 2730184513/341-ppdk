package edu.usm.ppdk.api.dto;
/** Used by the HTTP adapter to choose 201 or 200. Return the appropriate response payload separately. */
public record PrepareContextResultDTO(ContextInfoResponseDTO context, boolean created) { }
