package edu.usm.ppdk.api.dto;
import java.util.UUID;
public record PrepareContextRequestDTO(UUID contextId, UUID studentId, UUID planRevisionId, long expectedProfileVersion, UUID deviceId) { }
