package edu.usm.ppdk.api.dto;
import java.time.Instant;
import java.util.UUID;
public record ContextInfoResponseDTO(UUID contextId, UUID ownerTeacherId, UUID studentId, UUID planRevisionId,
                                     long profileVersion, String status, String bundleDigest, Instant createdAt, Instant activatedAt, Instant closedAt) { }
