package edu.usm.ppdk.api.dto;

import java.time.Instant;
import java.util.UUID;

/** The HTTP adapter writes nullable fields according to the concrete SessionView variant. */
public record SessionResponseDTO(String mode, UUID teacherId, UUID contextId, Instant expiresAt) { }
