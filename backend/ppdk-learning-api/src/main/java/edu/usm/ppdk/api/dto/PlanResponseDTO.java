package edu.usm.ppdk.api.dto;
import java.util.List;
import java.util.UUID;
public record PlanResponseDTO(UUID planId, UUID studentId, long version, UUID revisionId, List<PlanEntryDTO> entries) {
    public PlanResponseDTO { entries = List.copyOf(entries); }
}
